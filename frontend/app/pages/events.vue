<script setup lang="ts">
import { CalendarDays, CircleCheck, MapPin, Ticket } from "@lucide/vue";
import type { CampusEvent, EventCategory, TicketOrder, TicketTier } from "~/types/api";
import { apiMessage, apiStatus, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["ATTENDEE"],
  breadcrumb: ["Campus", "Browse events"],
});

const api = useApi();
const auth = useAuth();
const route = useRoute();
const user = await auth.currentUser();
const isAttendee = user?.role === "ATTENDEE";
const searchText = ref(typeof route.query.q === "string" ? route.query.q : "");
const categoryFilter = ref<EventCategory | "ALL">("ALL");
const timeFilter = ref<"ALL" | "UPCOMING" | "PAST">("UPCOMING");
const sortBy = ref<"SOONEST" | "LATEST" | "TITLE" | "AVAILABILITY">("SOONEST");
const events = ref<CampusEvent[]>([]);
const failedPosters = ref(new Set<string>());
const quantities = reactive<Record<string, number>>({});
const reservationErrors = reactive<Record<string, string>>({});
const error = ref("");
const success = ref("");
const createdOrderId = ref<string | null>(null);
const loading = ref(true);
const orderingTier = ref<string | null>(null);

function posterClass(event: CampusEvent) {
  return `event-poster-fallback--${event.category ?? "OTHER"}`;
}

function dismissReservationError(tierId: string) {
  delete reservationErrors[tierId];
}

async function loadEvents() {
  error.value = "";
  try {
    events.value = await api.request<CampusEvent[]>("/api/campus-events/published");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load events.");
  } finally {
    loading.value = false;
  }
}

await loadEvents();

watch(
  () => route.query.q,
  (query) => {
    searchText.value = typeof query === "string" ? query : "";
  },
  { immediate: true },
);

const visibleEvents = computed(() => {
  const query = searchText.value.trim().toLocaleLowerCase();
  const now = Date.now();
  return events.value
    .filter((event) => {
      const eventStart = event.startAt ? Date.parse(event.startAt) : null;
      const isPast = eventStart !== null && eventStart < now;
      const matchesTime = timeFilter.value === "ALL"
        || (timeFilter.value === "UPCOMING" ? !isPast : isPast);
      return matchesTime
        && (categoryFilter.value === "ALL" || (event.category ?? "OTHER") === categoryFilter.value)
        && (!query || [event.title, event.description, event.venue]
          .some((value) => value.toLocaleLowerCase().includes(query)));
    })
    .sort((left, right) => {
      if (sortBy.value === "TITLE") return left.title.localeCompare(right.title);
      if (sortBy.value === "AVAILABILITY") {
        return totalAvailable(right) - totalAvailable(left);
      }
      const leftTime = left.startAt ? Date.parse(left.startAt) : Number.MAX_SAFE_INTEGER;
      const rightTime = right.startAt ? Date.parse(right.startAt) : Number.MAX_SAFE_INTEGER;
      return sortBy.value === "LATEST" ? rightTime - leftTime : leftTime - rightTime;
    });
});

const categoryOptions: { value: EventCategory; label: string }[] = [
  { value: "ACADEMIC", label: "Academic" },
  { value: "ARTS_CULTURE", label: "Arts & culture" },
  { value: "SPORTS_RECREATION", label: "Sports & recreation" },
  { value: "COMMUNITY", label: "Community" },
  { value: "LEADERSHIP", label: "Leadership" },
  { value: "OTHER", label: "Other" },
];

function totalAvailable(event: CampusEvent) {
  return (event.tiers ?? []).reduce((total, tier) => total + availableSeats(tier), 0);
}

function availableSeats(tier: TicketTier) {
  return Math.max(0, tier.capacity - tier.soldCount);
}

function setQuantity(tierId: string, event: Event) {
  if (!(event.target instanceof HTMLSelectElement)) return;
  quantities[tierId] = Number(event.target.value);
}

function formatDate(value?: string | null) {
  if (!value) return "Date to be announced";
  return new Date(value).toLocaleString(undefined, {
    month: "short",
    day: "numeric",
    year: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}

function formatDateBadge(value?: string | null) {
  if (!value) return { month: "TBA", day: "—" };
  const date = new Date(value);
  return {
    month: date.toLocaleString(undefined, { month: "short" }).toUpperCase(),
    day: date.toLocaleString(undefined, { day: "2-digit" }),
  };
}

async function reserve(tier: TicketTier, eventTitle: string) {
  if (orderingTier.value) return;
  error.value = "";
  success.value = "";
  createdOrderId.value = null;
  delete reservationErrors[tier.id];
  orderingTier.value = tier.id;
  try {
    const order = await api.request<TicketOrder>("/api/ticket-orders", {
      method: "POST",
      body: {
        tierId: tier.id,
        quantity: quantities[tier.id] ?? 1,
      },
    });
    success.value = eventTitle;
    createdOrderId.value = order.id;
    await loadEvents();
  } catch (caught) {
    const message = apiMessage(caught, "Unable to reserve tickets.");
    if (apiStatus(caught) === 409) {
      await loadEvents();
      reservationErrors[tier.id] = message;
    } else {
      error.value = message;
    }
  } finally {
    orderingTier.value = null;
  }
}
</script>

<template>
  <WorkspaceShell
    title="Events"
    :eyebrow="isAttendee ? 'Discover campus' : 'Event workspace'"
    :description="
      isAttendee
        ? 'Find a campus gathering, compare ticket tiers, and reserve your place.'
        : 'Review event schedules, publication status, and ticket availability.'
    "
  >
    <template v-if="isAttendee" #actions>
      <NuxtLink class="button button-secondary" to="/tickets">
        <Ticket aria-hidden="true" />
        My tickets
      </NuxtLink>
    </template>

    <section v-if="success" class="reservation-success" role="status">
      <div class="reservation-success-copy">
        <CircleCheck aria-hidden="true" />
        <div>
          <h2>Reservation created</h2>
          <p>Your reservation for {{ success }} is ready. Complete payment to receive your ticket codes.</p>
        </div>
      </div>
      <div class="reservation-success-actions">
        <NuxtLink
          v-if="createdOrderId"
          class="button"
          :to="{ path: '/checkout', query: { orderId: createdOrderId } }"
        >
          Continue to payment
        </NuxtLink>
        <NuxtLink class="button button-secondary" to="/tickets">View my tickets</NuxtLink>
      </div>
    </section>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="loading-state">Loading events…</p>

    <section v-if="!loading" class="event-browser-filters" aria-label="Filter published events">
      <label class="event-browser-search">
        <span>Search</span>
        <input v-model="searchText" type="search" placeholder="Event, venue, or details" />
      </label>
      <label>
        Category
        <select v-model="categoryFilter">
          <option value="ALL">All categories</option>
          <option v-for="category in categoryOptions" :key="category.value" :value="category.value">
            {{ category.label }}
          </option>
        </select>
      </label>
      <label>
        When
        <select v-model="timeFilter">
          <option value="UPCOMING">Upcoming</option>
          <option value="PAST">Past</option>
          <option value="ALL">All dates</option>
        </select>
      </label>
      <label>
        Sort by
        <select v-model="sortBy">
          <option value="SOONEST">Soonest</option>
          <option value="LATEST">Latest</option>
          <option value="AVAILABILITY">Most available</option>
          <option value="TITLE">Event name</option>
        </select>
      </label>
    </section>

    <section v-if="!loading && visibleEvents.length" class="event-grid">
      <article v-for="event in visibleEvents" :key="event.id" class="event-card">
        <div class="event-poster-frame">
          <img
            v-if="event.posterUrl && !failedPosters.has(event.id)"
            :src="event.posterUrl"
            :alt="`${event.title} event poster`"
            loading="lazy"
            @error="failedPosters.add(event.id)"
          />
          <div v-else class="event-poster-fallback" :class="posterClass(event)" aria-hidden="true">
            <CalendarDays />
            <span>{{ categoryOptions.find((category) => category.value === (event.category ?? "OTHER"))?.label ?? "Campus event" }}</span>
          </div>
          <time v-if="event.startAt" class="event-date-badge" :datetime="event.startAt">
            <strong>{{ formatDateBadge(event.startAt).day }}</strong>
            <span>{{ formatDateBadge(event.startAt).month }}</span>
          </time>
        </div>

        <div class="event-card-content">
          <div class="event-card-top">
            <h2>{{ event.title }}</h2>
            <span class="event-category-badge">
              {{ categoryOptions.find((category) => category.value === (event.category ?? "OTHER"))?.label ?? "Other" }}
            </span>
          </div>
          <p class="event-description">{{ event.description }}</p>
          <div class="event-meta">
            <span><MapPin aria-hidden="true" />{{ event.venue }}</span>
            <span>
              <CalendarDays aria-hidden="true" />
              {{ formatDate(event.startAt) }}
            </span>
          </div>

          <div v-if="event.tiers?.length" class="tier-list">
            <div v-for="tier in event.tiers" :key="tier.id" class="tier-row-wrap">
              <div class="tier-row">
                <strong>{{ tier.name }}</strong>
                <span class="tier-price">{{ formatCentavos(tier.priceInCentavos) }}</span>
              </div>
              <div class="tier-capacity">
                <span class="tier-capacity-track" aria-hidden="true">
                  <span
                    :style="{
                      width: `${tier.capacity > 0
                        ? Math.min(100, (tier.soldCount / tier.capacity) * 100)
                        : 0}%`,
                    }"
                  />
                </span>
                <small>
                  {{ availableSeats(tier) > 0 ? `${availableSeats(tier)} seats left` : "Sold out" }}
                </small>
              </div>

              <div v-if="isAttendee && event.status === 'PUBLISHED'" class="reserve-row">
                <label class="visually-hidden" :for="`quantity-${tier.id}`">Quantity</label>
                <select
                  :id="`quantity-${tier.id}`"
                  :value="quantities[tier.id] ?? 1"
                  :disabled="availableSeats(tier) === 0 || orderingTier !== null"
                  @change="setQuantity(tier.id, $event)"
                >
                  <option
                    v-for="quantity in Math.min(5, availableSeats(tier))"
                    :key="quantity"
                    :value="quantity"
                  >
                    {{ quantity }}
                  </option>
                </select>
                <button
                  type="button"
                  class="button"
                  :disabled="availableSeats(tier) === 0 || orderingTier !== null"
                  @click="reserve(tier, event.title)"
                >
                  {{ orderingTier === tier.id ? "Reserving…" : "Reserve" }}
                </button>
              </div>

              <p v-if="reservationErrors[tier.id]" class="tier-reservation-alert" role="alert">
                <span>{{ reservationErrors[tier.id] }}</span>
                <button type="button" aria-label="Dismiss reservation message" @click="dismissReservationError(tier.id)">
                  ×
                </button>
              </p>
            </div>
          </div>
          <p v-else class="metric-note">Ticket tiers have not been added yet.</p>
        </div>
      </article>
    </section>

    <section v-else-if="!loading && !error" class="empty-state">
      <div>
        <CalendarDays aria-hidden="true" />
        <h2>{{ events.length ? "No events match these filters" : "No events to show yet" }}</h2>
        <p>
          {{
            events.length
              ? "Try another category or date range, or clear your search."
              : "Published campus events will appear here as soon as they are available."
          }}
        </p>
        <button
          v-if="events.length"
          class="button button-secondary"
          type="button"
          @click="categoryFilter = 'ALL'; timeFilter = 'ALL'; searchText = ''; sortBy = 'SOONEST'"
        >Clear filters</button>
      </div>
    </section>
  </WorkspaceShell>
</template>
