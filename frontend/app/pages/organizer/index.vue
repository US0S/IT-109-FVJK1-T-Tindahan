<script setup lang="ts">
import { CalendarDays, CircleDollarSign, ScanLine, Ticket } from "@lucide/vue";
import type { CampusEvent, SalesReport, TicketOrder } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["EVENT_ORGANIZER"],
  breadcrumb: ["Organizer", "Overview"],
});

const api = useApi();
const events = ref<CampusEvent[]>([]);
const orders = ref<TicketOrder[]>([]);
const reports = ref<SalesReport[]>([]);
const error = ref("");
const ticketUuid = ref("");
const verification = ref<{ message: string; success: boolean } | null>(null);
const verifying = ref(false);

async function loadWorkspace() {
  error.value = "";
  try {
    const [nextEvents, nextOrders, nextReports] = await Promise.all([
      api.request<CampusEvent[]>("/api/campus-events"),
      api.request<TicketOrder[]>("/api/ticket-orders"),
      api.request<SalesReport[]>("/api/campus-events/reports/sales"),
    ]);
    events.value = nextEvents;
    orders.value = nextOrders;
    reports.value = nextReports;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load organizer data.");
  }
}

await loadWorkspace();

const grossRevenue = computed(() =>
  reports.value.reduce((sum, report) => sum + report.revenueInCentavos, 0),
);
const ticketsSold = computed(() =>
  orders.value
    .filter((order) => order.status === "PAID" || order.status === "USED")
    .reduce((sum, order) => sum + order.quantity, 0),
);
const ticketsCheckedIn = computed(() =>
  orders.value
    .filter((order) => order.status === "USED")
    .reduce((sum, order) => sum + order.quantity, 0),
);
const recentOrders = computed(() => orders.value.slice(0, 5));

async function verifyTicket() {
  error.value = "";
  verification.value = null;
  verifying.value = true;
  try {
    const result = await api.request<TicketOrder>("/api/tickets/verify", {
      method: "POST",
      body: { ticket_uuid: ticketUuid.value.trim() },
    });
    verification.value = {
      message: `Ticket verified for ${result.attendee.username}.`,
      success: true,
    };
    ticketUuid.value = "";
    await loadWorkspace();
  } catch (caught) {
    verification.value = {
      message: apiMessage(caught, "Ticket verification failed."),
      success: false,
    };
  } finally {
    verifying.value = false;
  }
}
</script>

<template>
  <WorkspaceShell
    title="Organizer overview"
    eyebrow="Event operations"
    description="Track your event performance and keep check-in moving smoothly."
  >
    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <div class="workspace-stack">
      <section class="metric-grid metric-grid-four" aria-label="Organizer summary">
        <article class="metric-card">
          <CalendarDays aria-hidden="true" />
          <p class="metric-label">Events you manage</p>
          <p class="metric-value">{{ events.length }}</p>
          <p class="metric-note">Including events awaiting approval</p>
        </article>
        <article class="metric-card">
          <Ticket aria-hidden="true" />
          <p class="metric-label">Tickets sold</p>
          <p class="metric-value">{{ ticketsSold }}</p>
          <p class="metric-note">Paid and checked-in tickets</p>
        </article>
        <article class="metric-card">
          <CircleDollarSign aria-hidden="true" />
          <p class="metric-label">Gross revenue</p>
          <p class="metric-value">{{ formatCentavos(grossRevenue) }}</p>
          <p class="metric-note">From paid and used tickets</p>
        </article>
        <article class="metric-card">
          <ScanLine aria-hidden="true" />
          <p class="metric-label">Checked in</p>
          <p class="metric-value">{{ ticketsCheckedIn }}</p>
          <p class="metric-note">Validated at your event doors</p>
        </article>
      </section>

      <div class="organizer-bento">
        <div class="organizer-bento-primary">
          <section class="panel">
            <div class="panel-heading">
              <div>
                <h2>Your events</h2>
                <p>Approval status and ticket-tier coverage.</p>
              </div>
              <NuxtLink class="text-link" to="/organizer/events">Manage events</NuxtLink>
            </div>
            <div v-if="events.length" class="event-list">
              <NuxtLink
                v-for="event in events.slice(0, 5)"
                :key="event.id"
                class="event-list-row"
                to="/organizer/events"
              >
                <div>
                  <h3>{{ event.title }}</h3>
                  <p>{{ event.venue }} · {{ event.tiers?.length ?? 0 }} ticket tiers</p>
                </div>
                <span class="status-badge" :class="`status-${event.status.toLowerCase()}`">
                  {{ event.status.replaceAll("_", " ") }}
                </span>
              </NuxtLink>
            </div>
            <div v-else class="empty-state compact-empty-state">
              <div>
                <CalendarDays aria-hidden="true" />
                <h3>No events yet</h3>
                <p>Create an event to begin organizing campus activities.</p>
                <NuxtLink class="text-link" to="/organizer/events?create=1">Create an event</NuxtLink>
              </div>
            </div>
          </section>

          <section class="panel">
            <div class="panel-heading">
              <div>
                <h2>Recent ticket activity</h2>
                <p>Latest bookings across your events.</p>
              </div>
              <Ticket aria-hidden="true" />
            </div>
            <div v-if="recentOrders.length" class="sales-list">
              <article v-for="order in recentOrders" :key="order.id" class="sales-row">
                <div>
                  <strong>{{ order.attendee.username }} · {{ order.tier.event.title }}</strong>
                  <small>{{ order.quantity }} × {{ order.tier.name }}</small>
                </div>
                <div class="text-right">
                  <strong>{{ formatCentavos(order.tier.priceInCentavos * order.quantity) }}</strong>
                  <small><span class="status-badge" :class="`status-${order.status.toLowerCase()}`">{{ order.status }}</span></small>
                </div>
              </article>
            </div>
            <div v-else class="empty-state compact-empty-state">
              <div>
                <Ticket aria-hidden="true" />
                <h3>No ticket activity yet</h3>
                <p>New bookings will appear here as attendees reserve tickets.</p>
              </div>
            </div>
          </section>
        </div>

        <aside class="organizer-bento-side">
          <section class="panel">
            <div class="panel-heading">
              <div>
                <h2>Verify a ticket</h2>
                <p>Enter a ticket UUID to validate and check in its holder.</p>
              </div>
              <ScanLine aria-hidden="true" />
            </div>
            <form class="workspace-form" @submit.prevent="verifyTicket">
              <label for="ticket-uuid">Ticket UUID</label>
              <input
                id="ticket-uuid"
                v-model="ticketUuid"
                autocomplete="off"
                placeholder="Paste a ticket code"
                required
              />
              <button type="submit" :disabled="verifying">
                <ScanLine aria-hidden="true" />
                {{ verifying ? "Checking…" : "Verify ticket" }}
              </button>
            </form>
            <p
              v-if="verification"
              class="notice"
              :class="{ 'notice-success': verification.success }"
              role="status"
            >
              {{ verification.message }}
            </p>
            <NuxtLink class="button button-secondary organizer-scanner-link" to="/organizer/scanner">
              Open camera scanner
            </NuxtLink>
          </section>

          <section class="panel organizer-workspace-note">
            <p class="workspace-eyebrow">On event day</p>
            <h2>Keep your entrance moving.</h2>
            <p>Use the live camera scanner for QR codes or paste a UUID above for manual verification.</p>
            <NuxtLink class="text-link" to="/organizer/reports">Review sales and check-ins</NuxtLink>
          </section>
        </aside>
      </div>
    </div>
  </WorkspaceShell>
</template>
