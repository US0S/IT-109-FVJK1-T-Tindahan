<script setup lang="ts">
import { BadgeCheck, CalendarDays, CircleDollarSign, ClipboardList, Search } from "@lucide/vue";
import type { CampusEvent, EventStatus, SalesReport } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["SUPER_ADMIN"],
  breadcrumb: ["Student Affairs", "Event approvals"],
});

type EventFilter = "ALL" | EventStatus;

const api = useApi();
const route = useRoute();
const events = ref<CampusEvent[]>([]);
const reports = ref<SalesReport[]>([]);
const searchText = ref(typeof route.query.q === "string" ? route.query.q : "");
const selectedFilter = ref<EventFilter>("PENDING_APPROVAL");
const selectedEvent = ref<CampusEvent | null>(null);
const rejectionTarget = ref<CampusEvent | null>(null);
const rejectionNote = ref("");
const error = ref("");
const notice = ref("");
const loading = ref(true);
const updatingId = ref<string | null>(null);

watch(() => route.query.q, (query) => {
  searchText.value = typeof query === "string" ? query : "";
  selectedFilter.value = query ? "ALL" : "PENDING_APPROVAL";
}, { immediate: true });

const filters: Array<{ label: string; value: EventFilter }> = [
  { label: "Pending approval", value: "PENDING_APPROVAL" },
  { label: "Published", value: "PUBLISHED" },
  { label: "Rejected", value: "REJECTED" },
  { label: "All events", value: "ALL" },
];

async function loadEvents() {
  error.value = "";
  try {
    const [nextEvents, nextReports] = await Promise.all([
      api.request<CampusEvent[]>("/api/campus-events"),
      api.request<SalesReport[]>("/api/campus-events/reports/sales"),
    ]);
    events.value = nextEvents;
    reports.value = nextReports;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load event administration data.");
  } finally {
    loading.value = false;
  }
}

await loadEvents();

const counts = computed(() => ({
  all: events.value.length,
  pending: events.value.filter((event) => event.status === "PENDING_APPROVAL").length,
  published: events.value.filter((event) => event.status === "PUBLISHED").length,
  rejected: events.value.filter((event) => event.status === "REJECTED").length,
}));

const visibleEvents = computed(() => {
  const query = searchText.value.trim().toLocaleLowerCase();
  return events.value.filter((event) => {
    const statusMatches = selectedFilter.value === "ALL" || event.status === selectedFilter.value;
    const searchMatches = !query || [
      event.title,
      event.description,
      event.venue,
      event.organizer?.username ?? "",
    ].some((value) => value.toLocaleLowerCase().includes(query));
    return statusMatches && searchMatches;
  });
});

const totalRevenue = computed(() =>
  reports.value.reduce((sum, report) => sum + report.revenueInCentavos, 0),
);

function formatSchedule(event: CampusEvent) {
  if (!event.startAt) return "Schedule to be announced";
  const start = new Date(event.startAt).toLocaleString();
  return event.endAt ? `${start} – ${new Date(event.endAt).toLocaleString()}` : start;
}

function requestReject(event: CampusEvent) {
  rejectionTarget.value = event;
  rejectionNote.value = "";
}

async function decide(event: CampusEvent, decision: "approve" | "reject") {
  if (decision === "reject" && !rejectionNote.value.trim()) return;
  error.value = "";
  notice.value = "";
  updatingId.value = event.id;
  try {
    await api.request<CampusEvent>(`/api/campus-events/${event.id}/${decision}`, {
      method: "POST",
      ...(decision === "reject"
        ? { body: { reviewNotes: rejectionNote.value.trim() } }
        : {}),
    });
    notice.value = `${event.title} was ${decision === "approve" ? "approved" : "rejected"}.`;
    selectedEvent.value = null;
    rejectionTarget.value = null;
    await loadEvents();
  } catch (caught) {
    error.value = apiMessage(caught, `Unable to ${decision} this event.`);
  } finally {
    updatingId.value = null;
  }
}
</script>

<template>
  <WorkspaceShell
    title="Event approvals"
    eyebrow="Student Affairs"
    description="Inspect event details and make publication decisions using the campus-wide event record."
  >
    <template #actions>
      <NuxtLink class="button button-secondary" to="/admin">Administration overview</NuxtLink>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice notice-success" role="status">{{ notice }}</p>

    <div class="workspace-stack">
      <section class="metric-grid metric-grid-four" aria-label="Event administration summary">
      <article class="metric-card">
        <div class="flex items-center justify-between">
          <p class="metric-label">Events in system</p>
          <ClipboardList class="h-5 w-5 text-indigo-500" aria-hidden="true" />
        </div>
        <p class="metric-value">{{ counts.all }}</p>
        <p class="metric-note">Across all organizer accounts</p>
      </article>
      <article class="metric-card">
        <div class="flex items-center justify-between">
          <p class="metric-label">Awaiting review</p>
          <BadgeCheck class="h-5 w-5 text-amber-600" aria-hidden="true" />
        </div>
        <p class="metric-value">{{ counts.pending }}</p>
        <p class="metric-note">Pending approval</p>
      </article>
      <article class="metric-card">
        <div class="flex items-center justify-between">
          <p class="metric-label">Reported revenue</p>
          <CircleDollarSign class="h-5 w-5 text-indigo-500" aria-hidden="true" />
        </div>
        <p class="metric-value">{{ formatCentavos(totalRevenue) }}</p>
        <p class="metric-note">From paid and used ticket orders</p>
      </article>
      <article class="metric-card">
        <div class="flex items-center justify-between">
          <p class="metric-label">Published events</p>
          <CalendarDays class="h-5 w-5 text-indigo-500" aria-hidden="true" />
        </div>
        <p class="metric-value">{{ counts.published }}</p>
        <p class="metric-note">{{ counts.rejected }} rejected</p>
      </article>
    </section>

    <section class="panel">
      <div class="event-filter-bar admin-event-filter-bar">
        <div class="event-status-filter" role="tablist" aria-label="Filter events by status">
          <button
            v-for="filter in filters"
            :key="filter.value"
            class="button button-secondary"
            type="button"
            role="tab"
            :aria-selected="selectedFilter === filter.value"
            :class="{ 'is-active': selectedFilter === filter.value }"
            @click="selectedFilter = filter.value"
          >
            {{ filter.label }}
            <span class="filter-count">
              {{
                filter.value === "ALL" ? counts.all
                  : filter.value === "PENDING_APPROVAL" ? counts.pending
                    : filter.value === "PUBLISHED" ? counts.published : counts.rejected
              }}
            </span>
          </button>
        </div>
        <label class="event-search-filter search-with-icon">
          <span class="visually-hidden">Search events</span>
          <Search aria-hidden="true" />
          <input v-model="searchText" type="search" placeholder="Search title, venue, or organizer" />
        </label>
      </div>

      <p v-if="loading" class="loading-state">Loading events…</p>
      <div v-else-if="visibleEvents.length" class="event-list">
        <article v-for="event in visibleEvents" :key="event.id" class="event-list-row">
          <div class="event-list-main">
            <h2>{{ event.title }}</h2>
            <p>{{ event.venue }} · {{ event.organizer?.username ?? "Organizer" }}</p>
            <p>{{ formatSchedule(event) }}</p>
            <p v-if="event.status === 'REJECTED' && event.rejectionReason" class="error">
              Review note: {{ event.rejectionReason }}
            </p>
          </div>
          <div class="event-list-row-actions">
            <span class="status-badge" :class="`status-${event.status.toLowerCase()}`">
              {{ event.status.replaceAll("_", " ") }}
            </span>
            <button class="button button-secondary" type="button" @click="selectedEvent = event">
              Details
            </button>
            <button
              v-if="event.status === 'PENDING_APPROVAL'"
              type="button"
              :disabled="updatingId === event.id"
              @click="decide(event, 'approve')"
            >
              {{ updatingId === event.id ? "Saving…" : "Approve" }}
            </button>
            <button
              v-if="event.status === 'PENDING_APPROVAL'"
              class="button button-danger"
              type="button"
              :disabled="updatingId === event.id"
              @click="requestReject(event)"
            >
              Reject
            </button>
          </div>
        </article>
      </div>
      <div v-else-if="!loading" class="empty-state">
        <div>
          <CalendarDays aria-hidden="true" />
          <h2>No matching events</h2>
          <p>Try a different status tab or search term.</p>
        </div>
      </div>
      </section>
    </div>

    <div v-if="selectedEvent" class="modal-backdrop" @click.self="selectedEvent = null">
      <section
        class="panel event-detail-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="event-detail-title"
      >
        <div class="panel-heading">
          <div>
            <p class="workspace-eyebrow">Event inspection</p>
            <h2 id="event-detail-title">{{ selectedEvent.title }}</h2>
          </div>
          <button class="button button-secondary" type="button" @click="selectedEvent = null">
            Close
          </button>
        </div>
        <img
          v-if="selectedEvent.posterUrl"
          class="event-detail-poster"
          :src="selectedEvent.posterUrl"
          :alt="`Poster for ${selectedEvent.title}`"
        />
        <p>{{ selectedEvent.description }}</p>
        <p><strong>Venue:</strong> {{ selectedEvent.venue }}</p>
        <p><strong>Organizer:</strong> {{ selectedEvent.organizer?.username }}</p>
        <p><strong>Schedule:</strong> {{ formatSchedule(selectedEvent) }}</p>
        <section>
          <h3>Ticket tiers and capacity</h3>
          <div v-if="selectedEvent.tiers?.length" class="sales-list">
            <article v-for="tier in selectedEvent.tiers" :key="tier.id" class="sales-row">
              <span>{{ tier.name }}</span>
              <strong>
                {{ formatCentavos(tier.priceInCentavos) }} · {{ tier.soldCount }} / {{ tier.capacity }}
              </strong>
            </article>
          </div>
          <p v-else class="metric-note">No ticket tiers have been added.</p>
        </section>
        <p v-if="selectedEvent.rejectionReason" class="error">
          Previous review note: {{ selectedEvent.rejectionReason }}
        </p>
      </section>
    </div>

    <div v-if="rejectionTarget" class="modal-backdrop" @click.self="rejectionTarget = null">
      <section
        class="panel event-detail-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="reject-event-title"
      >
        <h2 id="reject-event-title">Reject {{ rejectionTarget.title }}</h2>
        <p>Provide a note so the organizer knows what needs to change.</p>
        <label class="workspace-form">
          Rejection note
          <textarea v-model="rejectionNote" rows="4" maxlength="2000" required />
        </label>
        <div class="approval-actions">
          <button
            class="button-danger"
            type="button"
            :disabled="!rejectionNote.trim() || updatingId === rejectionTarget.id"
            @click="decide(rejectionTarget, 'reject')"
          >
            {{ updatingId === rejectionTarget.id ? "Saving…" : "Confirm rejection" }}
          </button>
          <button class="button button-secondary" type="button" @click="rejectionTarget = null">
            Cancel
          </button>
        </div>
      </section>
    </div>
  </WorkspaceShell>
</template>
