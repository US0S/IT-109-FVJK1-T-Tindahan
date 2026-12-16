<script setup lang="ts">
import { BadgeCheck, ClipboardList, CircleDollarSign } from "@lucide/vue";
import type { CampusEvent, SalesReport } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["SUPER_ADMIN"],
});

const api = useApi();
const events = ref<CampusEvent[]>([]);
const reports = ref<SalesReport[]>([]);
const error = ref("");
const success = ref("");
const updatingEvent = ref<string | null>(null);

async function loadAdminData() {
  error.value = "";
  try {
    const [nextEvents, nextReports] = await Promise.all([
      api.request<CampusEvent[]>("/api/campus-events"),
      api.request<SalesReport[]>("/api/campus-events/reports/sales"),
    ]);
    events.value = nextEvents;
    reports.value = nextReports;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load administration data.");
  }
}

await loadAdminData();

const pendingEvents = computed(
  () => events.value.filter((event) => event.status === "PENDING_APPROVAL"),
);
const totalRevenue = computed(() =>
  reports.value.reduce((sum, report) => sum + report.revenueInCentavos, 0),
);

async function updateStatus(event: CampusEvent, decision: "approve" | "reject") {
  error.value = "";
  success.value = "";
  updatingEvent.value = event.id;
  try {
    await api.request(`/api/campus-events/${event.id}/${decision}`, {
      method: "POST",
    });
    success.value = `${event.title} was ${decision === "approve" ? "approved" : "rejected"}.`;
    await loadAdminData();
  } catch (caught) {
    error.value = apiMessage(caught, `Unable to ${decision} this event.`);
  } finally {
    updatingEvent.value = null;
  }
}
</script>

<template>
  <WorkspaceShell
    title="Administration"
    eyebrow="Super admin"
    description="Review publication requests and monitor campus-wide ticket revenue."
  >
    <div class="workspace-stack">
      <section class="metric-grid" aria-label="Administration summary">
        <article class="metric-card">
          <div class="flex items-center justify-between">
            <p class="metric-label">Events in system</p>
            <ClipboardList class="h-5 w-5 text-indigo-500" aria-hidden="true" />
          </div>
          <p class="metric-value">{{ events.length }}</p>
          <p class="metric-note">Across all organizer accounts</p>
        </article>
        <article class="metric-card">
          <div class="flex items-center justify-between">
            <p class="metric-label">Awaiting review</p>
            <BadgeCheck class="h-5 w-5 text-amber-600" aria-hidden="true" />
          </div>
          <p class="metric-value">{{ pendingEvents.length }}</p>
          <p class="metric-note">Pending approval</p>
        </article>
        <article class="metric-card">
          <div class="flex items-center justify-between">
            <p class="metric-label">Reported revenue</p>
            <CircleDollarSign class="h-5 w-5 text-indigo-500" aria-hidden="true" />
          </div>
          <p class="metric-value">{{ formatCentavos(totalRevenue) }}</p>
          <p class="metric-note">Paid and used ticket orders</p>
        </article>
      </section>

      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <p v-if="success" class="notice notice-success" role="status">
        {{ success }}
      </p>

      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Publication queue</h2>
            <p>Approve events that are ready to be published.</p>
          </div>
          <BadgeCheck class="h-5 w-5 text-indigo-500" aria-hidden="true" />
        </div>

        <div v-if="pendingEvents.length" class="approval-grid">
          <article
            v-for="event in pendingEvents"
            :key="event.id"
            class="approval-card"
          >
            <div class="event-card-top">
              <h3>{{ event.title }}</h3>
              <span class="status-badge status-pending_approval">Pending</span>
            </div>
            <p>{{ event.description }}</p>
            <p><strong>Venue:</strong> {{ event.venue }}</p>
            <p><strong>Organizer:</strong> {{ event.organizer?.username }}</p>
            <div class="approval-actions">
              <button
                type="button"
                :disabled="updatingEvent === event.id"
                @click="updateStatus(event, 'approve')"
              >
                {{ updatingEvent === event.id ? "Saving…" : "Approve event" }}
              </button>
              <button
                type="button"
                class="button-danger"
                :disabled="updatingEvent === event.id"
                @click="updateStatus(event, 'reject')"
              >
                Reject
              </button>
            </div>
          </article>
        </div>
        <div v-else class="empty-state">
          <div>
            <h3>Queue is clear</h3>
            <p>There are no events waiting for approval.</p>
          </div>
        </div>
      </section>

      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Sales overview</h2>
            <p>Revenue is shown in Philippine pesos from centavo totals.</p>
          </div>
          <NuxtLink class="text-link" to="/tickets">View ticket orders</NuxtLink>
        </div>
        <div v-if="reports.length" class="sales-list">
          <article
            v-for="report in reports"
            :key="report.eventId"
            class="sales-row"
          >
            <div>
              <strong>{{ report.title }}</strong>
              <small>{{ report.status.replaceAll("_", " ") }}</small>
            </div>
            <strong>{{ formatCentavos(report.revenueInCentavos) }}</strong>
          </article>
        </div>
        <div v-else class="empty-state">
          <div>
            <h3>No sales to report</h3>
            <p>Event revenue will appear here after ticket orders are paid.</p>
          </div>
        </div>
      </section>
    </div>
  </WorkspaceShell>
</template>
