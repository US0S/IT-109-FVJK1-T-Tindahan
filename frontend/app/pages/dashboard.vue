<script setup lang="ts">
import {
  ArrowUpRight,
  CalendarDays,
  CircleDollarSign,
  ReceiptText,
  Ticket,
} from "@lucide/vue";
import type { CampusEvent, SalesReport, TicketOrder } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({ middleware: "auth" });

const auth = useAuth();
const api = useApi();
await auth.currentUser();
const user = computed(() => auth.user.value);
const events = ref<CampusEvent[]>([]);
const orders = ref<TicketOrder[]>([]);
const reports = ref<SalesReport[]>([]);
const error = ref("");
const loading = ref(true);
const ordersAvailable = ref(true);

async function loadOverview() {
  error.value = "";
  const role = user.value?.role;
  const eventPath =
    role === "ATTENDEE"
      ? "/api/campus-events/published"
      : "/api/campus-events";
  const reportRequest =
    role === "EVENT_ORGANIZER" || role === "SUPER_ADMIN"
      ? api.request<SalesReport[]>("/api/campus-events/reports/sales")
      : Promise.resolve([] as SalesReport[]);

  const [eventResult, orderResult, reportResult] = await Promise.allSettled([
    api.request<CampusEvent[]>(eventPath),
    api.request<TicketOrder[]>("/api/ticket-orders"),
    reportRequest,
  ]);
  const failures: string[] = [];

  if (eventResult.status === "fulfilled") {
    events.value = eventResult.value;
  } else {
    failures.push(`Events: ${apiMessage(eventResult.reason, "Unable to load events.")}`);
  }
  if (orderResult.status === "fulfilled") {
    orders.value = orderResult.value;
    ordersAvailable.value = true;
  } else {
    ordersAvailable.value = false;
    failures.push(
      `Ticket orders: ${apiMessage(orderResult.reason, "Unable to load ticket orders.")}`,
    );
  }
  if (reportResult.status === "fulfilled") {
    reports.value = reportResult.value;
  } else {
    failures.push(
      `Sales summary: ${apiMessage(reportResult.reason, "Unable to load sales data.")}`,
    );
  }
  error.value = failures.join(" ");
  loading.value = false;
}

await loadOverview();

const isAttendee = computed(() => user.value?.role === "ATTENDEE");
const description = computed(() =>
  isAttendee.value
    ? `Welcome back, ${user.value?.username}. Find your next campus event.`
    : `Welcome back, ${user.value?.username}. Here is the latest activity across your workspace.`,
);
const ticketCount = computed(() =>
  orders.value.reduce((total, order) => total + order.quantity, 0),
);
const revenue = computed(() =>
  reports.value.reduce((total, report) => total + report.revenueInCentavos, 0),
);
const pendingEvents = computed(
  () => events.value.filter((event) => event.status === "PENDING_APPROVAL").length,
);
const metrics = computed(() => {
  if (isAttendee.value) {
    return [
      {
        label: "Published events",
        value: String(events.value.length),
        note: "Available to explore",
        icon: CalendarDays,
      },
      {
        label: "Ticket orders",
        value: ordersAvailable.value ? String(orders.value.length) : "—",
        note: ordersAvailable.value
          ? `${ticketCount.value} ticket${ticketCount.value === 1 ? "" : "s"} reserved`
          : "Ticket orders are unavailable",
        icon: Ticket,
      },
      {
        label: "Account",
        value: "Attendee",
        note: "Ready for your next event",
        icon: ArrowUpRight,
      },
    ];
  }

  return [
    {
      label: user.value?.role === "SUPER_ADMIN" ? "All events" : "Your events",
      value: String(events.value.length),
      note:
        user.value?.role === "SUPER_ADMIN"
          ? `${pendingEvents.value} awaiting approval`
          : "Across your workspace",
      icon: CalendarDays,
    },
    {
      label: "Tickets reserved",
      value: String(ticketCount.value),
      note: `${orders.value.length} ticket orders`,
      icon: Ticket,
    },
    {
      label: "Reported revenue",
      value: formatCentavos(revenue.value),
      note: "From paid and used tickets",
      icon: CircleDollarSign,
    },
  ];
});

function formatDate(value?: string | null) {
  if (!value) return "Date to be announced";
  return new Date(value).toLocaleDateString(undefined, {
    month: "short",
    day: "numeric",
    year: "numeric",
  });
}
</script>

<template>
  <WorkspaceShell
    title="Overview"
    eyebrow="Campus Events"
    :description="description"
  >
    <template #actions>
      <NuxtLink class="button button-secondary" to="/transactions">
        <ReceiptText aria-hidden="true" />
        Transactions
      </NuxtLink>
      <NuxtLink class="button button-secondary" to="/tickets">
        <Ticket aria-hidden="true" />
        View tickets
      </NuxtLink>
      <NuxtLink class="button" to="/events">
        <ArrowUpRight aria-hidden="true" />
        Explore events
      </NuxtLink>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="loading-state">Loading your overview…</p>

    <div v-else class="workspace-stack">
      <section class="metric-grid" aria-label="Workspace summary">
        <article v-for="metric in metrics" :key="metric.label" class="metric-card">
          <div class="flex items-center justify-between">
            <p class="metric-label">{{ metric.label }}</p>
            <component :is="metric.icon" class="h-5 w-5 text-indigo-500" />
          </div>
          <p class="metric-value">{{ metric.value }}</p>
          <p class="metric-note">{{ metric.note }}</p>
        </article>
      </section>

      <div class="workspace-columns">
        <section class="panel">
          <div class="panel-heading">
            <div>
              <h2>{{ isAttendee ? "Upcoming events" : "Your event activity" }}</h2>
              <p>
                {{
                  isAttendee
                    ? "A quick look at events available to you."
                    : "Events and their current publication status."
                }}
              </p>
            </div>
            <NuxtLink class="text-link" to="/events">View all</NuxtLink>
          </div>

          <div v-if="events.length" class="event-list">
            <NuxtLink
              v-for="event in events.slice(0, 4)"
              :key="event.id"
              to="/events"
              class="event-list-row"
            >
              <div>
                <h3>{{ event.title }}</h3>
                <p>{{ event.venue }} · {{ formatDate(event.startAt) }}</p>
              </div>
              <span
                class="status-badge"
                :class="`status-${event.status.toLowerCase()}`"
              >
                {{ event.status.replaceAll("_", " ") }}
              </span>
            </NuxtLink>
          </div>
          <div v-else class="empty-state">
            <div>
              <h3>No events to show yet</h3>
              <p>Events will appear here when they are published or assigned to you.</p>
              <NuxtLink class="text-link" to="/events">Browse events</NuxtLink>
            </div>
          </div>
        </section>

        <aside class="panel">
          <div class="panel-heading">
            <div>
              <h2>Quick links</h2>
              <p>Go straight to the next task.</p>
            </div>
          </div>
          <div class="quick-action-list">
            <NuxtLink class="quick-action" to="/events">
              <CalendarDays aria-hidden="true" />
              <span>Browse events</span>
            </NuxtLink>
            <NuxtLink class="quick-action" to="/tickets">
              <Ticket aria-hidden="true" />
              <span>{{ isAttendee ? "My ticket orders" : "Ticket orders" }}</span>
            </NuxtLink>
            <NuxtLink class="quick-action" to="/transactions">
              <ReceiptText aria-hidden="true" />
              <span>Transaction history</span>
            </NuxtLink>
            <NuxtLink
              v-if="user?.role === 'EVENT_ORGANIZER'"
              class="quick-action"
              to="/organizer"
            >
              <ArrowUpRight aria-hidden="true" />
              <span>Organizer tools</span>
            </NuxtLink>
            <NuxtLink
              v-if="user?.role === 'SUPER_ADMIN'"
              class="quick-action"
              to="/admin"
            >
              <ArrowUpRight aria-hidden="true" />
              <span>Review events</span>
            </NuxtLink>
          </div>
        </aside>
      </div>
    </div>
  </WorkspaceShell>
</template>
