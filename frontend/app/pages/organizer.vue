<script setup lang="ts">
import { CalendarDays, ScanLine, Ticket } from "@lucide/vue";
import type { CampusEvent, TicketOrder } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["EVENT_ORGANIZER", "SUPER_ADMIN"],
});

const api = useApi();
const events = ref<CampusEvent[]>([]);
const orders = ref<TicketOrder[]>([]);
const error = ref("");
const ticketUuid = ref("");
const verification = ref<{ message: string; success: boolean } | null>(null);
const verifying = ref(false);

async function loadWorkspace() {
  error.value = "";
  try {
    const [nextEvents, nextOrders] = await Promise.all([
      api.request<CampusEvent[]>("/api/campus-events"),
      api.request<TicketOrder[]>("/api/ticket-orders"),
    ]);
    events.value = nextEvents;
    orders.value = nextOrders;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load organizer data.");
  }
}

await loadWorkspace();

async function verifyTicket() {
  error.value = "";
  verification.value = null;
  verifying.value = true;
  try {
    const result = await api.request<TicketOrder>("/api/ticket-orders/verify", {
      method: "POST",
      body: { ticketUuid: ticketUuid.value.trim() },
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
    title="Organizer tools"
    eyebrow="Event operations"
    description="Keep your events organized and verify valid tickets at the door."
  >
    <template #actions>
      <NuxtLink class="button button-secondary" to="/events">
        <CalendarDays aria-hidden="true" />
        View events
      </NuxtLink>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <div class="workspace-stack">
      <section class="metric-grid">
        <article class="metric-card">
          <p class="metric-label">Events you manage</p>
          <p class="metric-value">{{ events.length }}</p>
          <p class="metric-note">Including events awaiting approval</p>
        </article>
        <article class="metric-card">
          <p class="metric-label">Ticket orders</p>
          <p class="metric-value">{{ orders.length }}</p>
          <p class="metric-note">Across your events</p>
        </article>
        <article class="metric-card">
          <p class="metric-label">Tickets reserved</p>
          <p class="metric-value">
            {{ orders.reduce((total, order) => total + order.quantity, 0) }}
          </p>
          <p class="metric-note">Check payment status before entry</p>
        </article>
      </section>

      <div class="management-grid">
        <section class="panel">
          <div class="panel-heading">
            <div>
              <h2>Verify a ticket</h2>
              <p>Enter the ticket UUID to validate and check in an attendee.</p>
            </div>
            <ScanLine class="h-5 w-5 text-indigo-500" aria-hidden="true" />
          </div>
          <form class="workspace-form" @submit.prevent="verifyTicket">
            <label for="ticket-uuid">Ticket UUID</label>
            <input
              id="ticket-uuid"
              v-model="ticketUuid"
              autocomplete="off"
              placeholder="Paste or scan a ticket code"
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
        </section>

        <section class="panel">
          <div class="panel-heading">
            <div>
              <h2>Your events</h2>
              <p>Current status and venue for each event you manage.</p>
            </div>
            <CalendarDays class="h-5 w-5 text-indigo-500" aria-hidden="true" />
          </div>
          <div v-if="events.length" class="event-list">
            <article
              v-for="event in events"
              :key="event.id"
              class="event-list-row"
            >
              <div>
                <h3>{{ event.title }}</h3>
                <p>{{ event.venue }} · {{ event.tiers?.length ?? 0 }} ticket tiers</p>
              </div>
              <span
                class="status-badge"
                :class="`status-${event.status.toLowerCase()}`"
              >
                {{ event.status.replaceAll("_", " ") }}
              </span>
            </article>
          </div>
          <div v-else class="empty-state">
            <div>
              <h3>No events yet</h3>
              <p>Events assigned to your organizer account will show here.</p>
            </div>
          </div>
        </section>
      </div>

      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Recent ticket orders</h2>
            <p>Order status, attendee, and tier across your events.</p>
          </div>
          <Ticket class="h-5 w-5 text-indigo-500" aria-hidden="true" />
        </div>
        <div v-if="orders.length" class="sales-list">
          <article v-for="order in orders.slice(0, 6)" :key="order.id" class="sales-row">
            <div>
              <strong>{{ order.attendee.username }} · {{ order.tier.event.title }}</strong>
              <small>{{ order.quantity }} × {{ order.tier.name }}</small>
            </div>
            <div class="text-right">
              <strong>{{ formatCentavos(order.tier.priceInCentavos * order.quantity) }}</strong>
              <small>{{ order.status }}</small>
            </div>
          </article>
        </div>
        <div v-else class="empty-state">
          <div>
            <h3>No ticket orders yet</h3>
            <p>Orders for your events will appear here.</p>
          </div>
        </div>
      </section>
    </div>
  </WorkspaceShell>
</template>
