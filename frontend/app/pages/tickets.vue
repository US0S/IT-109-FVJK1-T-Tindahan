<script setup lang="ts">
import {
  Calendar,
  ChevronLeft,
  ChevronRight,
  Copy,
  Mail,
  QrCode,
  Ticket,
  X,
} from "@lucide/vue";
import QrcodeVue from "qrcode.vue";
import type { TicketOrder } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["ATTENDEE"],
  breadcrumb: ["Account", "My tickets"],
});

const api = useApi();
const orders = ref<TicketOrder[]>([]);
const error = ref("");
const notice = ref("");
const loading = ref(true);
const page = ref(1);
const pageSize = 12;
const selectedTicket = ref<TicketOrder | null>(null);
const resendingOrderId = ref<string | null>(null);

async function loadOrders() {
  error.value = "";
  try {
    orders.value = await api.request<TicketOrder[]>("/api/ticket-orders");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load ticket orders.");
  } finally {
    loading.value = false;
  }
}

await loadOrders();

const pageCount = computed(() => Math.max(1, Math.ceil(orders.value.length / pageSize)));
const pageOrders = computed(() =>
  orders.value.slice((page.value - 1) * pageSize, page.value * pageSize),
);
const unpaidCount = computed(() =>
  orders.value.filter((order) => order.status === "UNPAID" && !order.pendingCheckout).length,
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

function isPaid(order: TicketOrder) {
  return order.status === "PAID" || order.status === "USED";
}

async function copyTicketCode(order: TicketOrder) {
  error.value = "";
  notice.value = "";
  if (!navigator.clipboard?.writeText) {
    error.value = "Copying is not available in this browser. Select and copy the ticket code manually.";
    return;
  }
  try {
    await navigator.clipboard.writeText(order.ticketUuid);
    notice.value = "Ticket code copied.";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to copy the ticket code. Select and copy it manually.");
  }
}

async function resendTicketEmail(order: TicketOrder) {
  error.value = "";
  notice.value = "";
  resendingOrderId.value = order.id;
  try {
    await api.request(`/api/ticket-orders/${order.id}/resend-ticket-email`, {
      method: "POST",
    });
    notice.value = "Ticket email sent again.";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to resend the ticket email.");
  } finally {
    resendingOrderId.value = null;
  }
}
</script>

<template>
  <WorkspaceShell
    title="My tickets"
    eyebrow="Your activity"
    description="Keep your event bookings, ticket codes, and payment details close."
  >
    <template #actions>
      <NuxtLink v-if="unpaidCount > 0" class="button" to="/checkout">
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
    <p v-if="notice" class="notice notice-success" role="status">{{ notice }}</p>
    <p v-if="loading" class="loading-state">Loading your ticket orders…</p>

    <section v-else-if="orders.length" class="ticket-grid">
      <article v-for="order in pageOrders" :key="order.id" class="ticket-card">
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
          <span><strong>Quantity</strong>{{ order.quantity }}</span>
          <span>
            <strong>Order total</strong>
            {{ formatCentavos(order.tier.priceInCentavos * order.quantity) }}
          </span>
          <span>
            <strong>{{ isPaid(order) ? "Purchased" : "Ordered" }}</strong>
            {{ formatDate(order.createdAt) }}
          </span>
        </div>

        <p class="ticket-code">
          {{ isPaid(order) ? "Ticket code" : "Order reference" }}:
          {{ order.ticketUuid }}
        </p>

        <div v-if="order.status === 'UNPAID'" class="ticket-card-actions">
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
        <div v-else-if="isPaid(order)" class="ticket-card-actions">
          <button
            class="button button-secondary"
            type="button"
            @click="selectedTicket = order"
          >
            <QrCode aria-hidden="true" />
            Preview QR
          </button>
          <button
            class="button button-secondary"
            type="button"
            @click="copyTicketCode(order)"
          >
            <Copy aria-hidden="true" />
            Copy code
          </button>
          <button
            class="button button-secondary"
            type="button"
            :disabled="resendingOrderId === order.id"
            @click="resendTicketEmail(order)"
          >
            <Mail aria-hidden="true" />
            {{ resendingOrderId === order.id ? "Sending…" : "Resend email" }}
          </button>
        </div>
      </article>
    </section>

    <section v-else-if="!loading" class="empty-state">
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

    <nav
      v-if="!loading && orders.length > pageSize"
      class="pagination-controls"
      aria-label="Ticket pages"
    >
      <button
        class="button button-secondary"
        type="button"
        :disabled="page === 1"
        @click="page -= 1"
      >
        <ChevronLeft aria-hidden="true" />
        Previous
      </button>
      <span>Page {{ page }} of {{ pageCount }}</span>
      <button
        class="button button-secondary"
        type="button"
        :disabled="page >= pageCount"
        @click="page += 1"
      >
        Next
        <ChevronRight aria-hidden="true" />
      </button>
    </nav>

    <div
      v-if="selectedTicket"
      class="ticket-qr-modal"
      role="dialog"
      aria-modal="true"
      aria-labelledby="ticket-qr-title"
      @click.self="selectedTicket = null"
    >
      <section class="ticket-qr-dialog">
        <header class="ticket-qr-header">
          <div>
            <p class="workspace-eyebrow">Admit ticket</p>
            <h2 id="ticket-qr-title">{{ selectedTicket.tier.event.title }}</h2>
          </div>
          <button
            class="icon-button"
            type="button"
            aria-label="Close QR preview"
            @click="selectedTicket = null"
          >
            <X aria-hidden="true" />
          </button>
        </header>
        <QrcodeVue
          class="ticket-qr-code"
          :value="selectedTicket.ticketUuid"
          :size="240"
          level="M"
          render-as="svg"
          aria-label="Ticket QR code"
        />
        <p class="ticket-qr-uuid">{{ selectedTicket.ticketUuid }}</p>
        <p>Show this code to event staff at check-in.</p>
        <button class="button button-secondary" type="button" @click="selectedTicket = null">
          Close
        </button>
      </section>
    </div>
  </WorkspaceShell>
</template>
