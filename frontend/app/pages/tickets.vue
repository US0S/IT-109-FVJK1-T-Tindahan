<script setup lang="ts">
import { Calendar, Ticket } from "@lucide/vue";
import type { TicketOrder } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({ middleware: "auth" });

const api = useApi();
const auth = useAuth();
const user = await auth.currentUser();
const orders = ref<TicketOrder[]>([]);
const error = ref("");
const loading = ref(true);

try {
  orders.value = await api.request<TicketOrder[]>("/api/ticket-orders");
} catch (caught) {
  error.value = apiMessage(caught, "Unable to load ticket orders.");
} finally {
  loading.value = false;
}

const pageDescription = computed(() =>
  user?.role === "ATTENDEE"
    ? "Your event bookings and ticket references, all in one place."
    : "Ticket orders for events you manage.",
);

function statusClass(status: TicketOrder["status"]) {
  return `status-${status.toLowerCase()}`;
}

function formatDate(value: string) {
  return new Date(value).toLocaleDateString(undefined, {
    month: "short",
    day: "numeric",
    year: "numeric",
  });
}
const unpaidCount = computed(() =>
  orders.value.filter((order) => order.status === "UNPAID" && !order.pendingCheckout).length,
);
</script>

<template>
  <WorkspaceShell
    title="Tickets"
    eyebrow="Your activity"
    :description="pageDescription"
  >
    <template #actions>
      <NuxtLink
        v-if="user?.role === 'ATTENDEE' && unpaidCount > 0"
        class="button"
        to="/checkout"
      >
        <Ticket aria-hidden="true" />
        Checkout {{ unpaidCount }} unpaid
      </NuxtLink>
      <NuxtLink class="button button-secondary" to="/transactions">
        <Ticket aria-hidden="true" />
        Transaction history
      </NuxtLink>
      <NuxtLink class="button" to="/events">
        <Calendar aria-hidden="true" />
        Browse events
      </NuxtLink>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-else-if="loading" class="loading-state">Loading your ticket orders…</p>

    <section v-else-if="orders.length" class="ticket-grid">
      <article v-for="order in orders" :key="order.id" class="ticket-card">
        <div class="ticket-card-top">
          <div>
            <p class="workspace-eyebrow">{{ order.tier.event.title }}</p>
            <h2>{{ order.tier.name }}</h2>
          </div>
          <span class="status-badge" :class="statusClass(order.status)">
            {{ order.status }}
          </span>
        </div>

        <div class="ticket-details">
          <span>
            <strong>Quantity</strong>
            {{ order.quantity }}
          </span>
          <span>
            <strong>Order total</strong>
            {{ formatCentavos(order.tier.priceInCentavos * order.quantity) }}
          </span>
          <span>
            <strong>{{ order.status === "UNPAID" ? "Ordered" : "Purchased" }}</strong>
            {{ formatDate(order.createdAt) }}
          </span>
          <span v-if="user?.role !== 'ATTENDEE'">
            <strong>Attendee</strong>
            {{ order.attendee.username }}
          </span>
        </div>

        <p class="ticket-code">
          {{ order.status === "UNPAID" ? "Order reference" : "Ticket code" }}:
          {{ order.ticketUuid }}
        </p>
        <div v-if="user?.role === 'ATTENDEE' && order.status === 'UNPAID'" class="ticket-card-actions">
          <NuxtLink
            v-if="!order.pendingCheckout"
            class="button button-secondary"
            :to="{ path: '/checkout', query: { orderId: order.id } }"
          >
            <Ticket aria-hidden="true" />
            Pay this order
          </NuxtLink>
          <NuxtLink
            v-else
            class="button button-secondary"
            :to="{
              path: '/payment/processing',
              query: { referenceId: order.pendingCheckout.referenceId },
            }"
          >
            <Ticket aria-hidden="true" />
            Resume payment
          </NuxtLink>
        </div>
      </article>
    </section>

    <section v-else class="empty-state">
      <div>
        <Ticket aria-hidden="true" />
        <h2>No ticket orders yet</h2>
        <p>
          Once you reserve a ticket for a published campus event, it will appear
          here with its status and reference.
        </p>
        <NuxtLink class="button" to="/events">Explore events</NuxtLink>
      </div>
    </section>
  </WorkspaceShell>
</template>
