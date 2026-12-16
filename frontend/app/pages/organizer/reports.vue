<script setup lang="ts">
import { ChartNoAxesCombined, Download } from "@lucide/vue";
import type { OrganizerSalesReport } from "~/types/api";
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

async function loadReports() {
  const requestId = ++reportRequestId;
  error.value = "";
  if (fromDate.value && toDate.value && fromDate.value > toDate.value) {
    error.value = "The start date must be on or before the end date.";
    reports.value = [];
    loading.value = false;
    return;
  }
  const query = new URLSearchParams();
  if (fromDate.value) query.set("from", fromDate.value);
  if (toDate.value) query.set("to", toDate.value);
  const queryString = query.toString();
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
    }
  } finally {
    if (requestId === reportRequestId) loading.value = false;
  }
}

await loadReports();
watch([fromDate, toDate], () => void loadReports());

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
const capacityRows = computed(() => visibleReports.value.map((report) => ({
  ...report,
  utilization: report.totalCapacity > 0
    ? Math.min(100, Math.round((report.reservedTickets / report.totalCapacity) * 100))
    : 0,
})));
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

function csvCell(value: string | number) {
  return `"${String(value).replaceAll('"', '""')}"`;
}

function exportCsv() {
  const rows = [
    ["Event", "Status", "Ticket tier", "Price (centavos)", "Capacity", "Reserved tickets", "Paid tickets", "Used tickets", "Revenue (centavos)"],
    ...visibleReports.value.flatMap((report) =>
      report.tiers.map((tier) => [
        report.title,
        report.status,
        tier.name,
        tier.priceInCentavos,
        tier.capacity,
        tier.reservedTickets,
        tier.paidTickets,
        tier.usedTickets,
        tier.revenueInCentavos,
      ]),
    ),
  ];
  const csv = `\uFEFF${rows.map((row) => row.map(csvCell).join(",")).join("\r\n")}`;
  const objectUrl = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const anchor = document.createElement("a");
  anchor.href = objectUrl;
  anchor.download = "campus-event-sales.csv";
  anchor.click();
  URL.revokeObjectURL(objectUrl);
}
</script>

<template>
  <WorkspaceShell
    title="Sales reports"
    eyebrow="Organizer workspace"
    description="Review ticket revenue, tier performance, and capacity for events owned by your account."
  >
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="loading-state">Loading your sales reports…</p>

    <template v-else>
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
          <section class="panel">
            <div class="panel-heading">
              <div>
                <h2>Revenue by ticket tier</h2>
                <p>Amounts use the order’s saved price in PHP centavos.</p>
              </div>
            </div>
            <div v-if="tierRows.length" class="report-tier-list">
              <article v-for="tier in tierRows" :key="tier.tierId" class="report-tier-row">
                <div>
                  <strong>{{ tier.name }}</strong>
                  <small>{{ tier.eventTitle }} · {{ tier.paidTickets }} paid / {{ tier.capacity }} capacity</small>
                </div>
                <strong>{{ formatCentavos(tier.revenueInCentavos) }}</strong>
              </article>
            </div>
            <p v-else class="metric-note">No ticket tiers have been added to these events.</p>
          </section>

          <section class="panel">
            <div class="panel-heading">
              <div>
                <h2>Capacity utilization</h2>
                <p>Reserved inventory compared with each event’s capacity.</p>
              </div>
            </div>
            <div class="capacity-list">
              <article v-for="report in capacityRows" :key="report.eventId" class="capacity-row">
                <div class="capacity-row-heading">
                  <strong>{{ report.title }}</strong>
                  <span>{{ report.utilization }}%</span>
                </div>
                <div
                  class="capacity-track"
                  role="progressbar"
                  :aria-label="`${report.title} capacity reserved`"
                  :aria-valuenow="report.utilization"
                  aria-valuemin="0"
                  aria-valuemax="100"
                >
                  <span :style="{ width: `${report.utilization}%` }" />
                </div>
                <small>{{ report.reservedTickets }} / {{ report.totalCapacity }} reserved</small>
              </article>
            </div>
          </section>
        </div>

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
      </section>

      <section v-else class="empty-state">
        <div>
          <ChartNoAxesCombined aria-hidden="true" />
          <h2>No events to report</h2>
          <p>Events owned by your organizer account will appear here.</p>
          <NuxtLink class="button" to="/organizer/events">View my events</NuxtLink>
        </div>
      </section>
    </template>
  </WorkspaceShell>
</template>
