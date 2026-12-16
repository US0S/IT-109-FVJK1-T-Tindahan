<script setup lang="ts">
import { CalendarDays, MapPin, Ticket } from "@lucide/vue";
import type { CampusEvent, TicketOrder, TicketTier } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({ middleware: "auth" });

const api = useApi();
const auth = useAuth();
const user = await auth.currentUser();
const isAttendee = user?.role === "ATTENDEE";
const canCreateEvent = ["ATTENDEE", "EVENT_ORGANIZER", "SUPER_ADMIN"].includes(
  user?.role ?? "",
);
const events = ref<CampusEvent[]>([]);
const quantities = reactive<Record<string, number>>({});
const error = ref("");
const success = ref("");
const showOrderLinks = ref(false);
const loading = ref(true);
const orderingTier = ref<string | null>(null);
const showCreateForm = ref(false);
const creatingEvent = ref(false);
const eventDraft = reactive({
  title: "",
  description: "",
  venue: "",
  posterUrl: "",
  startAt: "",
  endAt: "",
});
interface TierDraft {
  name: string;
  price: string | number;
  capacity: string;
}
const newTier = (): TierDraft => ({ name: "", price: "", capacity: "" });
const tierDrafts = ref<TierDraft[]>([newTier()]);

async function loadEvents() {
  error.value = "";
  try {
    events.value = await api.request<CampusEvent[]>("/api/campus-events");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load events.");
  } finally {
    loading.value = false;
  }
}

await loadEvents();

function addTierDraft() {
  tierDrafts.value.push(newTier());
}

function removeTierDraft(index: number) {
  if (tierDrafts.value.length > 1) tierDrafts.value.splice(index, 1);
}

function priceToCentavos(value: string | number) {
  const [whole, fraction = ""] = String(value).split(".");
  return Number(whole) * 100 + Number((fraction + "00").slice(0, 2));
}

async function createEvent() {
  error.value = "";
  success.value = "";
  showOrderLinks.value = false;
  const pricePattern = /^\d{1,8}(?:\.\d{1,2})?$/;
  const tiersPayload = tierDrafts.value.map((tier) => ({
    name: tier.name.trim(),
    priceInCentavos: priceToCentavos(tier.price),
    capacity: Number(tier.capacity),
  }));
  if (!eventDraft.title.trim() || !eventDraft.description.trim() || !eventDraft.venue.trim()) {
    error.value = "Complete the event title, description, and venue.";
    return;
  }
  if (!eventDraft.startAt || !eventDraft.endAt
    || !Number.isFinite(Date.parse(eventDraft.startAt))
    || !Number.isFinite(Date.parse(eventDraft.endAt))
    || Date.parse(eventDraft.endAt) <= Date.parse(eventDraft.startAt)) {
    error.value = "Choose valid event dates and ensure the end is after the start.";
    return;
  }
  if (tierDrafts.value.some((tier) => {
    const priceInCentavos = priceToCentavos(tier.price);
    const capacity = Number(tier.capacity);
    return !tier.name.trim()
      || !pricePattern.test(String(tier.price))
      || !Number.isInteger(capacity)
      || capacity < 1
      || priceInCentavos > 2147483647;
  })) {
    error.value = "Enter a tier name, a price with up to two decimals, and a positive whole-number capacity.";
    return;
  }

  creatingEvent.value = true;
  try {
    await api.request<CampusEvent>("/api/campus-events", {
      method: "POST",
      body: {
        title: eventDraft.title.trim(),
        description: eventDraft.description.trim(),
        venue: eventDraft.venue.trim(),
        posterUrl: eventDraft.posterUrl.trim() || null,
        startAt: new Date(eventDraft.startAt).toISOString(),
        endAt: new Date(eventDraft.endAt).toISOString(),
        tiers: tiersPayload,
      },
    });
    success.value = "Event submitted for review with its ticket tiers.";
    Object.assign(eventDraft, {
      title: "",
      description: "",
      venue: "",
      posterUrl: "",
      startAt: "",
      endAt: "",
    });
    tierDrafts.value = [newTier()];
    showCreateForm.value = false;
    await loadEvents();
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to create the event.");
  } finally {
    creatingEvent.value = false;
  }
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

async function reserve(tier: TicketTier, eventTitle: string) {
  error.value = "";
  success.value = "";
  showOrderLinks.value = true;
  orderingTier.value = tier.id;
  try {
    await api.request<TicketOrder>("/api/ticket-orders", {
      method: "POST",
      body: {
        tierId: tier.id,
        quantity: quantities[tier.id] ?? 1,
      },
    });
    success.value = `Your order for ${eventTitle} was created. You can review it in Tickets.`;
    await loadEvents();
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to reserve tickets.");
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
    <template #actions>
      <button
        v-if="canCreateEvent"
        class="button"
        type="button"
        @click="showCreateForm = !showCreateForm"
      >
        {{ showCreateForm ? "Close form" : "Create event" }}
      </button>
      <NuxtLink class="button button-secondary" to="/tickets">
        <Ticket aria-hidden="true" />
        My tickets
      </NuxtLink>
    </template>

    <p v-if="success" class="notice notice-success" role="status">
      {{ success }}
      <template v-if="showOrderLinks">
        <NuxtLink class="text-link" to="/transactions">View transaction</NuxtLink>
        <NuxtLink class="text-link" to="/tickets">View ticket codes</NuxtLink>
      </template>
    </p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="loading-state">Loading events…</p>

    <section v-if="showCreateForm && canCreateEvent" class="panel event-create-panel">
      <div class="panel-heading">
        <div>
          <h2>Create a campus event</h2>
          <p>New events are submitted for Super Admin approval.</p>
        </div>
      </div>
      <form class="workspace-form event-create-form" @submit.prevent="createEvent">
        <label>
          Event title
          <input v-model="eventDraft.title" maxlength="160" required />
        </label>
        <label>
          Description
          <textarea v-model="eventDraft.description" rows="3" maxlength="4000" required />
        </label>
        <label>
          Venue
          <input v-model="eventDraft.venue" maxlength="255" required />
        </label>
        <label>
          Poster URL (optional)
          <input v-model="eventDraft.posterUrl" type="url" maxlength="255" />
        </label>
        <div class="event-date-grid">
          <label>
            Starts
            <input v-model="eventDraft.startAt" type="datetime-local" required />
          </label>
          <label>
            Ends
            <input v-model="eventDraft.endAt" type="datetime-local" required />
          </label>
        </div>
        <div class="tier-editor-heading">
          <div>
            <h3>Ticket tiers</h3>
            <p>Add one or more prices and capacities.</p>
          </div>
          <button class="button button-secondary" type="button" @click="addTierDraft">
            Add tier
          </button>
        </div>
        <div v-for="(tier, index) in tierDrafts" :key="index" class="tier-editor-row">
          <label>
            Tier name
            <input v-model="tier.name" maxlength="100" required />
          </label>
          <label>
            Price (PHP)
            <input v-model="tier.price" type="number" min="0" step="0.01" required />
          </label>
          <label>
            Capacity
            <input v-model="tier.capacity" type="number" min="1" step="1" required />
          </label>
          <button
            class="button button-secondary tier-remove-button"
            type="button"
            :disabled="tierDrafts.length === 1"
            :aria-label="`Remove tier ${index + 1}`"
            @click="removeTierDraft(index)"
          >
            Remove
          </button>
        </div>
        <button type="submit" :disabled="creatingEvent">
          {{ creatingEvent ? "Submitting…" : "Submit for approval" }}
        </button>
      </form>
    </section>

    <section v-if="!loading && events.length" class="event-grid">
      <article v-for="event in events" :key="event.id" class="event-card">
        <div class="event-card-top">
          <h2>{{ event.title }}</h2>
          <span
            class="status-badge"
            :class="`status-${event.status.toLowerCase()}`"
          >
            {{ event.status.replaceAll("_", " ") }}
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
          <div
            v-for="tier in event.tiers"
            :key="tier.id"
            class="tier-row-wrap"
          >
            <div class="tier-row">
              <div>
                <strong>{{ tier.name }}</strong>
                <small>
                  {{
                    availableSeats(tier) > 0
                      ? `${availableSeats(tier)} seats available`
                      : "Sold out"
                  }}
                </small>
              </div>
              <span class="tier-price">
                {{ formatCentavos(tier.priceInCentavos) }}
              </span>
            </div>

            <div v-if="isAttendee && event.status === 'PUBLISHED'" class="reserve-row">
              <select
                :value="quantities[tier.id] ?? 1"
                :aria-label="`Quantity for ${tier.name}`"
                :disabled="availableSeats(tier) === 0"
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
                :disabled="
                  availableSeats(tier) === 0 || orderingTier === tier.id
                "
                @click="reserve(tier, event.title)"
              >
                {{
                  orderingTier === tier.id
                    ? "Reserving…"
                    : "Reserve tickets"
                }}
              </button>
            </div>
          </div>
        </div>
        <p v-else class="metric-note">Ticket tiers have not been added yet.</p>
      </article>
    </section>

    <section v-else-if="!loading && !error" class="empty-state">
      <div>
        <CalendarDays aria-hidden="true" />
        <h2>No events to show yet</h2>
        <p>
          Published campus events will appear here as soon as they are
          available.
        </p>
      </div>
    </section>
  </WorkspaceShell>
</template>
