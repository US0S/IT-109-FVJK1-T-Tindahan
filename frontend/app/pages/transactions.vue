<script setup lang="ts">
import {
  ChevronLeft,
  ChevronRight,
  Printer,
  ReceiptText,
  RefreshCw,
  Search,
  Ticket,
  X,
} from "@lucide/vue";
import type { TicketOrder, TicketStatus } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["ATTENDEE"],
  breadcrumb: ["Account", "Transactions"],
});

type TransactionFilter = "ALL" | TicketStatus;

const api = useApi();
const route = useRoute();
const orders = ref<TicketOrder[]>([]);
const filter = ref<TransactionFilter>("ALL");
const searchText = ref(typeof route.query.q === "string" ? route.query.q : "");
const error = ref("");
const loading = ref(true);
const page = ref(1);
const receiptOrder = ref<TicketOrder | null>(null);
const pageSize = 15;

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

watch(
  () => route.query.q,
  (query) => {
    searchText.value = typeof query === "string" ? query : "";
  },
  { immediate: true },
);
watch([filter, searchText], () => {
  page.value = 1;
});

const filters: { label: string; value: TransactionFilter }[] = [
  { label: "All", value: "ALL" },
  { label: "Unpaid", value: "UNPAID" },
  { label: "Paid", value: "PAID" },
  { label: "Used", value: "USED" },
  { label: "Cancelled", value: "CANCELLED" },
];

const filteredOrders = computed(() => {
  const query = searchText.value.trim().toLocaleLowerCase();
  return orders.value.filter((order) => {
    const matchesStatus = filter.value === "ALL" || order.status === filter.value;
    const searchable = [
      order.tier.event.title,
      order.tier.name,
      order.id,
      order.ticketUuid,
      order.paymentReference,
      order.status,
    ];
    const matchesSearch = !query
      || searchable.some((value) => value?.toLocaleLowerCase().includes(query));
    return matchesStatus && matchesSearch;
  });
});
const pageCount = computed(() => Math.max(1, Math.ceil(filteredOrders.value.length / pageSize)));
const pageOrders = computed(() => {
  const start = (page.value - 1) * pageSize;
  return filteredOrders.value.slice(start, start + pageSize);
});
watch(pageCount, (count) => {
  if (page.value > count) page.value = count;
});
const unpaidCount = computed(
  () => orders.value.filter((order) => order.status === "UNPAID").length,
);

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

function canShowReceipt(order: TicketOrder) {
  return order.status === "PAID" || order.status === "USED";
}

function printReceipt() {
  if (receiptOrder.value) window.print();
}
</script>

<template>
  <WorkspaceShell
    title="Transactions"
    eyebrow="Order history"
    description="Search your ticket orders, review payment status, and access receipts."
  >
    <template #actions>
      <NuxtLink v-if="unpaidCount" class="button" to="/checkout">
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
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <section class="panel transaction-panel">
      <div class="panel-heading transaction-panel-heading">
        <div>
          <h2>Transaction history</h2>
          <p>Order details and payment status for your ticket reservations.</p>
        </div>
        <span class="transaction-count">{{ filteredOrders.length }} found</span>
      </div>

      <label class="transaction-search">
        <Search aria-hidden="true" />
        <input
          v-model="searchText"
          type="search"
          placeholder="Search events, order or payment reference"
          aria-label="Search transactions"
        />
      </label>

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
      <div v-else-if="pageOrders.length" class="transaction-list">
        <article
          v-for="order in pageOrders"
          :key="order.id"
          class="transaction-card"
        >
          <div class="transaction-card-main">
            <div class="transaction-event">
              <span class="transaction-icon">
                <Ticket aria-hidden="true" />
              </span>
              <div>
                <h3>{{ order.tier.event.title }}</h3>
                <p>{{ order.tier.name }} · {{ order.quantity }} ticket(s)</p>
              </div>
            </div>
            <div class="transaction-meta">
              <span><strong>Order</strong>{{ order.id.slice(0, 8).toUpperCase() }}</span>
              <span><strong>Date</strong>{{ formatDate(order.createdAt) }}</span>
              <span>
                <strong>Payment reference</strong>
                {{ order.paymentReference || (order.status === "UNPAID" ? "Not paid" : "No external reference") }}
              </span>
            </div>
          </div>
          <div class="transaction-card-summary">
            <span class="status-badge" :class="statusClass(order.status)">
              {{ order.status }}
            </span>
            <div class="transaction-total">
              <span>Total</span>
              <strong>{{ formatCentavos(order.tier.priceInCentavos * order.quantity) }}</strong>
            </div>
            <button
              v-if="canShowReceipt(order)"
              class="button button-secondary transaction-receipt-button"
              type="button"
              @click="receiptOrder = order"
            >
              <ReceiptText aria-hidden="true" />
              View receipt
            </button>
          </div>
        </article>
      </div>
      <div v-else-if="!loading" class="empty-state">
        <div>
          <ReceiptText aria-hidden="true" />
          <h3>
            {{
              orders.length
                ? "No matching transactions"
                : "No transactions yet"
            }}
          </h3>
          <p>
            {{
              orders.length
                ? "Try another search or status filter."
                : "Your ticket reservations will appear here after you reserve a place at an event."
            }}
          </p>
          <NuxtLink v-if="!orders.length" class="button" to="/events">Explore events</NuxtLink>
        </div>
      </div>

      <nav
        v-if="!loading && filteredOrders.length > pageSize"
        class="pagination-controls"
        aria-label="Transaction pages"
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
    </section>

    <div
      v-if="receiptOrder"
      class="receipt-modal"
      role="dialog"
      aria-modal="true"
      aria-labelledby="receipt-title"
      @click.self="receiptOrder = null"
    >
      <section class="receipt-dialog">
        <header class="receipt-modal-actions">
          <h2 id="receipt-title">Payment receipt</h2>
          <button
            class="icon-button"
            type="button"
            aria-label="Close receipt"
            @click="receiptOrder = null"
          >
            <X aria-hidden="true" />
          </button>
        </header>
        <div class="receipt-print-area">
          <p class="workspace-eyebrow">Campus Events</p>
          <h2>{{ receiptOrder.tier.event.title }}</h2>
          <p>Ticket purchase receipt</p>
          <dl>
            <div><dt>Order</dt><dd>{{ receiptOrder.id }}</dd></div>
            <div><dt>Ticket tier</dt><dd>{{ receiptOrder.tier.name }}</dd></div>
            <div><dt>Quantity</dt><dd>{{ receiptOrder.quantity }}</dd></div>
            <div><dt>Payment status</dt><dd>{{ receiptOrder.status }}</dd></div>
            <div>
              <dt>Payment reference</dt>
              <dd>{{ receiptOrder.paymentReference || "Not provided" }}</dd>
            </div>
            <div>
              <dt>Paid at</dt>
              <dd>
                {{
                  receiptOrder.paidAt
                    ? formatDate(receiptOrder.paidAt)
                    : formatDate(receiptOrder.createdAt)
                }}
              </dd>
            </div>
          </dl>
          <p class="receipt-total">
            Total paid
            <strong>
              {{
                formatCentavos(
                  receiptOrder.tier.priceInCentavos * receiptOrder.quantity,
                )
              }}
            </strong>
          </p>
        </div>
        <footer class="receipt-modal-actions">
          <button
            class="button button-secondary"
            type="button"
            @click="receiptOrder = null"
          >
            Close
          </button>
          <button class="button" type="button" @click="printReceipt">
            <Printer aria-hidden="true" />
            Download / print
          </button>
        </footer>
      </section>
    </div>
  </WorkspaceShell>
</template>
