<script setup lang="ts">
import {
  CircleDollarSign,
  Clock3,
  ReceiptText,
  RefreshCw,
  Ticket,
} from "@lucide/vue";
import type { TicketOrder, TicketStatus } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({ middleware: "auth" });

type TransactionFilter = "ALL" | TicketStatus;

const api = useApi();
const auth = useAuth();
const user = await auth.currentUser();
const orders = ref<TicketOrder[]>([]);
const filter = ref<TransactionFilter>("ALL");
const error = ref("");
const loading = ref(true);

async function loadTransactions() {
  error.value = "";
  loading.value = true;
  try {
    orders.value = await api.request<TicketOrder[]>("/api/ticket-orders");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load transactions.");
  } finally {
    loading.value = false;
  }
}

await loadTransactions();

const filteredOrders = computed(() =>
  filter.value === "ALL"
    ? orders.value
    : orders.value.filter((order) => order.status === filter.value),
);
const pendingCount = computed(
  () => orders.value.filter((order) => order.status === "UNPAID").length,
);
const settledAmount = computed(() =>
  orders.value
    .filter((order) => order.status === "PAID" || order.status === "USED")
    .reduce(
      (total, order) => total + order.tier.priceInCentavos * order.quantity,
      0,
    ),
);
const filters: { label: string; value: TransactionFilter }[] = [
  { label: "All", value: "ALL" },
  { label: "Unpaid", value: "UNPAID" },
  { label: "Paid", value: "PAID" },
  { label: "Used", value: "USED" },
  { label: "Cancelled", value: "CANCELLED" },
];

function formatDate(value: string) {
  return new Date(value).toLocaleString("en-PH", {
    year: "numeric",
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}

function statusClass(status: TicketStatus) {
  return `status-${status.toLowerCase()}`;
}
</script>

<template>
  <WorkspaceShell
    title="Transactions"
    eyebrow="Order history"
    description="Track each ticket reservation, payment status, and transaction total."
  >
    <template #actions>
      <NuxtLink
        v-if="user?.role === 'ATTENDEE' && pendingCount > 0"
        class="button"
        to="/checkout"
      >
        <Ticket aria-hidden="true" />
        Checkout unpaid
      </NuxtLink>
      <button
        class="button button-secondary"
        type="button"
        :disabled="loading"
        @click="loadTransactions"
      >
        <RefreshCw aria-hidden="true" />
        {{ loading ? "Refreshing…" : "Refresh" }}
      </button>
      <NuxtLink class="button" to="/events">
        <Ticket aria-hidden="true" />
        Browse events
      </NuxtLink>
    </template>

    <div class="workspace-stack">
      <section class="transaction-summary-grid" aria-label="Transaction summary">
        <article class="metric-card">
          <div class="transaction-metric-heading">
            <p class="metric-label">Total transactions</p>
            <ReceiptText aria-hidden="true" />
          </div>
          <p class="metric-value">{{ orders.length }}</p>
          <p class="metric-note">Ticket orders in your account</p>
        </article>
        <article class="metric-card">
          <div class="transaction-metric-heading">
            <p class="metric-label">Awaiting payment</p>
            <Clock3 aria-hidden="true" />
          </div>
          <p class="metric-value">{{ pendingCount }}</p>
          <p class="metric-note">Reservations currently marked unpaid</p>
        </article>
        <article class="metric-card">
          <div class="transaction-metric-heading">
            <p class="metric-label">Paid total</p>
            <CircleDollarSign aria-hidden="true" />
          </div>
          <p class="metric-value">{{ formatCentavos(settledAmount) }}</p>
          <p class="metric-note">Paid and used ticket orders</p>
        </article>
      </section>

      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <section class="panel transaction-panel">
        <div class="panel-heading transaction-panel-heading">
          <div>
            <h2>Transaction history</h2>
            <p>Order details and payment status for your ticket reservations.</p>
          </div>
          <span class="transaction-count">{{ filteredOrders.length }} shown</span>
        </div>

        <div class="transaction-filters" aria-label="Filter transactions">
          <button
            v-for="option in filters"
            :key="option.value"
            type="button"
            class="transaction-filter"
            :class="{ 'is-selected': filter === option.value }"
            :aria-pressed="filter === option.value"
            @click="filter = option.value"
          >
            {{ option.label }}
          </button>
        </div>

        <p v-if="loading" class="loading-state">Loading your transactions…</p>
        <div v-else-if="filteredOrders.length" class="transaction-list">
          <article
            v-for="order in filteredOrders"
            :key="order.id"
            class="transaction-card"
          >
            <div class="transaction-card-heading">
              <div class="transaction-event">
                <span class="transaction-icon">
                  <Ticket aria-hidden="true" />
                </span>
                <div>
                  <h3>{{ order.tier.event.title }}</h3>
                  <p>{{ order.tier.name }} · {{ order.quantity }} ticket(s)</p>
                </div>
              </div>
              <span class="status-badge" :class="statusClass(order.status)">
                {{ order.status }}
              </span>
            </div>

            <div class="transaction-card-details">
              <div>
                <span>Order reference</span>
                <strong>{{ order.id.slice(0, 8).toUpperCase() }}</strong>
              </div>
              <div>
                <span>Order date</span>
                <strong>{{ formatDate(order.createdAt) }}</strong>
              </div>
              <div>
                <span>Payment reference</span>
                <strong>
                  {{
                    order.paymentReference ||
                    (order.status === "UNPAID" ? "Not paid" : "No external reference")
                  }}
                </strong>
              </div>
              <div class="transaction-total">
                <span>Total</span>
                <strong>
                  {{ formatCentavos(order.tier.priceInCentavos * order.quantity) }}
                </strong>
              </div>
            </div>
          </article>
        </div>
        <div v-else class="empty-state">
          <div>
            <ReceiptText aria-hidden="true" />
            <h3>
              {{ filter === "ALL" ? "No transactions yet" : `No ${filter.toLowerCase()} transactions` }}
            </h3>
            <p>
              {{
                filter === "ALL"
                  ? "Your ticket reservations will appear here after you reserve a place at an event."
                  : "Try another status filter or browse events to make a reservation."
              }}
            </p>
            <NuxtLink class="button" to="/events">Explore events</NuxtLink>
          </div>
        </div>
      </section>
    </div>
  </WorkspaceShell>
</template>
