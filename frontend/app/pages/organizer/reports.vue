<script setup lang="ts">
import { ChartNoAxesCombined, Download } from "@lucide/vue";
import type { OrganizerSalesReport, PagedResponse, SalesOrderRow } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["EVENT_ORGANIZER"],
  breadcrumb: ["Organizer", "Sales Reports"],
});

const api = useApi();
const reports = ref<OrganizerSalesReport[]>([]);
const selectedEventId = ref("");
const fromDate = ref("");
const toDate = ref("");
const error = ref("");
const loading = ref(true);
let reportRequestId = 0;
const orderRows = ref<SalesOrderRow[]>([]);
const orderPage = ref(0);
const orderTotalPages = ref(0);
const orderTotalItems = ref(0);
const orderLoading = ref(false);
const orderError = ref("");
let orderRequestId = 0;

function reportQuery(includeEvent = false) {
  const query = new URLSearchParams();
  if (includeEvent && selectedEventId.value) query.set("eventId", selectedEventId.value);
  if (fromDate.value) query.set("from", fromDate.value);
  if (toDate.value) query.set("to", toDate.value);
  return query.toString();
}

async function loadReports() {
  const requestId = ++reportRequestId;
  error.value = "";
  if (fromDate.value && toDate.value && fromDate.value > toDate.value) {
    error.value = "The start date must be on or before the end date.";
    reports.value = [];
    loading.value = false;
    return;
  }
  const queryString = reportQuery();
  const suffix = queryString ? `?${queryString}` : "";
  loading.value = true;
  try {
    const result = await api.request<OrganizerSalesReport[]>(
      `/api/campus-events/reports/sales/details${suffix}`,
    );
    if (requestId === reportRequestId) reports.value = result;
  } catch (caught) {
    if (requestId === reportRequestId) {
      error.value = apiMessage(caught, "Unable to load your sales reports.");
      reports.value = [];
    }
  } finally {
    if (requestId === reportRequestId) loading.value = false;
  }
}

async function loadOrderRows() {
  const requestId = ++orderRequestId;
  const query = reportQuery(true);
  const params = new URLSearchParams(query);
  params.set("page", String(orderPage.value));
  params.set("size", "15");
  orderLoading.value = true;
  orderError.value = "";
  try {
    const result = await api.request<PagedResponse<SalesOrderRow>>(
      `/api/campus-events/reports/sales/orders?${params.toString()}`,
    );
    if (requestId !== orderRequestId) return;
    orderRows.value = result.items;
    orderTotalPages.value = result.totalPages;
    orderTotalItems.value = result.totalItems;
  } catch (caught) {
    if (requestId === orderRequestId) {
      orderError.value = apiMessage(caught, "Unable to load the order ledger.");
      orderRows.value = [];
    }
  } finally {
    if (requestId === orderRequestId) orderLoading.value = false;
  }
}

await loadReports();
watch([fromDate, toDate], () => void loadReports());
watch([fromDate, toDate, selectedEventId], () => {
  orderPage.value = 0;
  void loadOrderRows();
});
watch(orderPage, () => void loadOrderRows());
await loadOrderRows();

const visibleReports = computed(() => selectedEventId.value
  ? reports.value.filter((report) => report.eventId === selectedEventId.value)
  : reports.value);

const totalRevenue = computed(() =>
  visibleReports.value.reduce((sum, report) => sum + report.revenueInCentavos, 0),
);
const totalCapacity = computed(() =>
  visibleReports.value.reduce((sum, report) => sum + report.totalCapacity, 0),
);
const reservedTickets = computed(() =>
  visibleReports.value.reduce((sum, report) => sum + report.reservedTickets, 0),
);
const paidTickets = computed(() =>
  visibleReports.value.reduce((sum, report) => sum + report.paidTickets, 0),
);
const usedTickets = computed(() =>
  visibleReports.value.reduce((sum, report) => sum + report.usedTickets, 0),
);
const checkInRate = computed(() => paidTickets.value
  ? Math.round((usedTickets.value / paidTickets.value) * 100)
  : 0);
const remainingCapacity = computed(() =>
  Math.max(0, totalCapacity.value - reservedTickets.value),
);
const tierRows = computed(() =>
  visibleReports.value.flatMap((report) =>
    report.tiers.map((tier) => ({ ...tier, eventTitle: report.title })),
  ),
);
const topEvents = computed(() => [...visibleReports.value]
  .sort((left, right) => right.revenueInCentavos - left.revenueInCentavos)
  .slice(0, 5));
const dailyRows = computed(() => {
  const grouped = new Map<string, { orders: number; tickets: number; revenueInCentavos: number }>();
  for (const report of visibleReports.value) {
    for (const day of report.dailySales) {
      const current = grouped.get(day.date) ?? { orders: 0, tickets: 0, revenueInCentavos: 0 };
      current.orders += day.orders;
      current.tickets += day.tickets;
      current.revenueInCentavos += day.revenueInCentavos;
      grouped.set(day.date, current);
    }
  }
  return [...grouped.entries()]
    .map(([date, totals]) => ({ date, ...totals }))
    .sort((left, right) => left.date.localeCompare(right.date))
    .slice(-14);
});
const maxDailyRevenue = computed(() =>
  Math.max(0, ...dailyRows.value.map((day) => day.revenueInCentavos)),
);

function exportCsv() {
  const query = reportQuery(true);
  window.location.assign(`/api/campus-events/reports/sales/export${query ? `?${query}` : ""}`);
}

function resetFilters() {
  selectedEventId.value = "";
  fromDate.value = "";
  toDate.value = "";
}

function capacityPercent(reserved: number, capacity: number) {
  return capacity > 0 ? Math.min(100, Math.round((reserved / capacity) * 100)) : 0;
}

function handleOrderErrorRetry() {
  void loadOrderRows();
}
</script>

<template>
  <WorkspaceShell
    title="Sales reports"
    eyebrow="Organizer workspace"
    description="Review ticket revenue, tier performance, and capacity for events owned by your account."
  >
    <div v-if="error" class="report-error error" role="alert">
      <span>{{ error }}</span>
      <button class="button button-secondary" type="button" @click="loadReports">Retry</button>
    </div>
    <p v-if="loading" class="loading-state">Loading your sales reports…</p>

    <template v-else-if="!error">
      <section class="report-toolbar panel" aria-label="Report filters">
        <label>
          Event
          <select v-model="selectedEventId">
            <option value="">All my events</option>
            <option v-for="report in reports" :key="report.eventId" :value="report.eventId">
              {{ report.title }}
            </option>
          </select>
        </label>
        <label>
          From
          <input v-model="fromDate" type="date" />
        </label>
        <label>
          To
          <input v-model="toDate" type="date" />
        </label>
        <button
          class="button button-secondary"
          type="button"
          :disabled="!selectedEventId && !fromDate && !toDate"
          @click="resetFilters"
        >
          Reset
        </button>
        <button
          class="button button-secondary"
          type="button"
          :disabled="!visibleReports.length"
          @click="exportCsv"
        >
          <Download aria-hidden="true" />
          Export CSV
        </button>
      </section>

      <section v-if="visibleReports.length" class="workspace-stack">
        <section class="metric-grid metric-grid-four report-metrics" aria-label="Sales totals">
          <article class="metric-card">
            <p class="metric-label">Gross revenue</p>
            <p class="metric-value">{{ formatCentavos(totalRevenue) }}</p>
            <p class="metric-note">Paid and used orders</p>
          </article>
          <article class="metric-card">
            <p class="metric-label">Paid tickets</p>
            <p class="metric-value">{{ paidTickets }}</p>
            <p class="metric-note">Across {{ visibleReports.length }} event{{ visibleReports.length === 1 ? "" : "s" }}</p>
          </article>
          <article class="metric-card">
            <p class="metric-label">Check-in rate</p>
            <p class="metric-value">{{ checkInRate }}%</p>
            <p class="metric-note">{{ usedTickets }} of {{ paidTickets }} paid tickets used</p>
          </article>
          <article class="metric-card">
            <p class="metric-label">Remaining capacity</p>
            <p class="metric-value">{{ remainingCapacity }}</p>
            <p class="metric-note">After paid and unpaid reservations</p>
          </article>
        </section>

        <div class="report-analytics-grid">
          <div class="report-main-column">
            <section class="panel">
              <div class="panel-heading">
                <div>
                  <h2>Daily paid ticket sales</h2>
                  <p>Last {{ dailyRows.length }} reporting day{{ dailyRows.length === 1 ? "" : "s" }} in UTC.</p>
                </div>
                <ChartNoAxesCombined aria-hidden="true" />
              </div>
              <div v-if="dailyRows.length" class="sales-chart" role="img" aria-label="Daily revenue bar chart">
                <div v-for="day in dailyRows" :key="day.date" class="sales-chart-column">
                  <strong>{{ formatCentavos(day.revenueInCentavos) }}</strong>
                  <span
                    class="sales-chart-bar"
                    :style="{
                      height: `${maxDailyRevenue
                        ? Math.max(8, day.revenueInCentavos / maxDailyRevenue * 140)
                        : 8}px`,
                    }"
                    :aria-label="`${day.date}: ${day.tickets} tickets`"
                  />
                  <time :datetime="day.date">{{ day.date.slice(5) }}</time>
                </div>
              </div>
              <div v-else class="empty-state report-empty-state">
                <div>
                  <ChartNoAxesCombined aria-hidden="true" />
                  <h3>No daily sales yet</h3>
                  <p>Daily totals appear after an order is paid.</p>
                </div>
              </div>
            </section>

            <section class="panel report-ledger-panel">
              <div class="panel-heading">
                <div>
                  <h2>Paid order ledger</h2>
                  <p>
                    {{ orderTotalItems }} paid order{{ orderTotalItems === 1 ? "" : "s" }}
                    match these filters.
                  </p>
                </div>
              </div>
              <p v-if="orderError" class="error" role="alert">
                {{ orderError }}
                <button class="text-link" type="button" @click="handleOrderErrorRetry">Retry</button>
              </p>
              <p v-else-if="orderLoading" class="loading-state" role="status">Loading paid orders…</p>
              <div v-else-if="orderRows.length" class="report-ledger-scroll">
                <table class="report-ledger">
                  <thead>
                    <tr>
                      <th scope="col">Attendee</th>
                      <th scope="col">Event / tier</th>
                      <th scope="col">Quantity</th>
                      <th scope="col">Paid</th>
                      <th scope="col">Reference</th>
                      <th scope="col">Total</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="order in orderRows" :key="order.orderId">
                      <td>{{ order.attendeeName }}</td>
                      <td>{{ order.eventTitle }}<small>{{ order.tierName }}</small></td>
                      <td>{{ order.quantity }}</td>
                      <td><span class="status-badge" :class="`status-${order.status.toLowerCase()}`">{{ order.status }}</span></td>
                      <td>{{ order.paymentReference || order.orderId }}</td>
                      <td>{{ formatCentavos(order.totalInCentavos) }}</td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div v-else class="empty-state compact-empty-state">
                <div>
                  <ChartNoAxesCombined aria-hidden="true" />
                  <h3>No paid orders match these filters</h3>
                  <p>Try a different event or date range. Paid orders appear here after payment is confirmed.</p>
                </div>
              </div>
              <div v-if="orderRows.length && orderTotalPages > 1" class="pagination-controls">
                <button
                  class="button button-secondary"
                  type="button"
                  :disabled="orderPage <= 0"
                  @click="orderPage -= 1"
                >Previous</button>
                <span>Page {{ orderPage + 1 }} of {{ orderTotalPages }}</span>
                <button
                  class="button button-secondary"
                  type="button"
                  :disabled="orderPage + 1 >= orderTotalPages"
                  @click="orderPage += 1"
                >Next</button>
              </div>
            </section>
          </div>

          <aside class="report-side-column">
            <section class="panel">
              <div class="panel-heading">
                <div>
                  <h2>Tier performance</h2>
                  <p>Paid ticket sales and reserved capacity by tier.</p>
                </div>
              </div>
              <div v-if="tierRows.length" class="report-tier-list">
                <article v-for="tier in tierRows" :key="tier.tierId" class="report-tier-row">
                  <div class="report-tier-heading">
                    <span><strong>{{ tier.name }}</strong><small>{{ tier.eventTitle }}</small></span>
                    <strong>{{ formatCentavos(tier.revenueInCentavos) }}</strong>
                  </div>
                  <div
                    class="capacity-track"
                    role="progressbar"
                    :aria-label="`${tier.name} reserved capacity`"
                    :aria-valuenow="capacityPercent(tier.reservedTickets, tier.capacity)"
                    aria-valuemin="0"
                    aria-valuemax="100"
                  >
                    <span :style="{ width: `${capacityPercent(tier.reservedTickets, tier.capacity)}%` }" />
                  </div>
                  <small class="report-tier-summary">
                    {{ tier.paidTickets }} paid · {{ tier.reservedTickets }} / {{ tier.capacity }} reserved
                  </small>
                </article>
              </div>
              <p v-else class="metric-note">No ticket tiers have been added to these events.</p>
            </section>

            <section class="panel">
              <div class="panel-heading">
                <div>
                  <h2>Top events</h2>
                  <p>Ranked by confirmed ticket revenue.</p>
                </div>
              </div>
              <div class="top-event-list">
                <article v-for="report in topEvents" :key="report.eventId" class="top-event-row">
                  <div>
                    <strong>{{ report.title }}</strong>
                    <small>{{ report.paidTickets }} paid · {{ report.reservedTickets }} / {{ report.totalCapacity }} reserved</small>
                  </div>
                  <strong>{{ formatCentavos(report.revenueInCentavos) }}</strong>
                </article>
              </div>
            </section>
          </aside>
        </div>
      </section>

      <section v-else class="empty-state">
        <div>
          <ChartNoAxesCombined aria-hidden="true" />
          <h2>No events to report</h2>
          <p>Events owned by your organizer account will appear here.</p>
          <div class="report-empty-actions">
            <NuxtLink class="button" to="/organizer/events?create=1">Create event</NuxtLink>
            <NuxtLink class="button button-secondary" to="/organizer/events">View my events</NuxtLink>
          </div>
          <ol class="report-empty-guide">
            <li><strong>1</strong><span>Create event<br />and ticket tiers</span></li>
            <li><strong>2</strong><span>Sell tickets<br />and issue QR passes</span></li>
            <li><strong>3</strong><span>Track sales<br />and check-ins</span></li>
          </ol>
        </div>
      </section>
    </template>
  </WorkspaceShell>
</template>
