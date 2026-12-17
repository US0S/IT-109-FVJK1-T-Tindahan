<script setup lang="ts">
import { BadgeCheck, CalendarDays, CircleDollarSign, ClipboardList, UsersRound } from "@lucide/vue";
import type {
  CampusEvent,
  OrganizationType,
  PasswordResetQueuePage,
  SalesReport,
} from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["SUPER_ADMIN"],
  breadcrumb: ["Student Affairs", "Administration"],
});

interface PendingApplication {
  id: string;
  username: string;
  organizationName: string;
  organizationType: OrganizationType;
  createdAt: string;
}

const api = useApi();
const events = ref<CampusEvent[]>([]);
const reports = ref<SalesReport[]>([]);
const applications = ref<PendingApplication[]>([]);
const pendingResetCount = ref(0);
const error = ref("");
const success = ref("");
const updatingEvent = ref<string | null>(null);

async function loadAdminData() {
  error.value = "";
  const [eventResult, reportResult, applicationResult, resetResult] = await Promise.allSettled([
    api.request<CampusEvent[]>("/api/campus-events"),
    api.request<SalesReport[]>("/api/campus-events/reports/sales"),
    api.request<PendingApplication[]>("/api/organizer-applications/pending"),
    api.request<PasswordResetQueuePage>("/api/admin/password-reset-requests?page=0&size=1"),
  ]);
  const failures: string[] = [];

  if (eventResult.status === "fulfilled") events.value = eventResult.value;
  else failures.push(`Events: ${apiMessage(eventResult.reason, "Unable to load events.")}`);
  if (reportResult.status === "fulfilled") reports.value = reportResult.value;
  else failures.push(`Sales: ${apiMessage(reportResult.reason, "Unable to load sales data.")}`);
  if (applicationResult.status === "fulfilled") applications.value = applicationResult.value;
  else failures.push(`Applications: ${apiMessage(applicationResult.reason, "Unable to load organizer applications.")}`);
  if (resetResult.status === "fulfilled") pendingResetCount.value = resetResult.value.pendingCount;
  else failures.push(`Password resets: ${apiMessage(resetResult.reason, "Unable to load reset requests.")}`);
  error.value = failures.join(" ");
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
  const reviewNotes = decision === "reject"
    ? window.prompt("Enter the reason for rejecting this event:")?.trim()
    : undefined;
  if (decision === "reject" && !reviewNotes) return;
  updatingEvent.value = event.id;
  try {
    await api.request(`/api/campus-events/${event.id}/${decision}`, {
      method: "POST",
      ...(reviewNotes ? { body: { reviewNotes } } : {}),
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
    title="Administration overview"
    eyebrow="Super admin"
    description="Prioritize event reviews, organizer access, and campus-wide performance."
  >
    <div class="workspace-stack">
      <section class="metric-grid metric-grid-four" aria-label="Administration summary">
        <article class="metric-card">
          <ClipboardList aria-hidden="true" />
          <p class="metric-label">Events in system</p>
          <p class="metric-value">{{ events.length }}</p>
          <p class="metric-note">Across all organizer accounts</p>
        </article>
        <article class="metric-card">
          <BadgeCheck aria-hidden="true" />
          <p class="metric-label">Awaiting review</p>
          <p class="metric-value">{{ pendingEvents.length }}</p>
          <p class="metric-note">Events pending approval</p>
        </article>
        <article class="metric-card">
          <UsersRound aria-hidden="true" />
          <p class="metric-label">Organizer applications</p>
          <p class="metric-value">{{ applications.length }}</p>
          <p class="metric-note">Waiting for access review</p>
        </article>
        <article class="metric-card">
          <CircleDollarSign aria-hidden="true" />
          <p class="metric-label">Reported revenue</p>
          <p class="metric-value">{{ formatCentavos(totalRevenue) }}</p>
          <p class="metric-note">From paid and used ticket orders</p>
        </article>
      </section>

      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <p v-if="success" class="notice notice-success" role="status">{{ success }}</p>

      <div class="admin-bento">
        <section class="panel admin-bento-primary">
          <div class="panel-heading">
            <div>
              <h2>Publication queue</h2>
              <p>Approve events that are ready to be published.</p>
            </div>
            <NuxtLink class="text-link" to="/admin/events">View all</NuxtLink>
          </div>

          <div v-if="pendingEvents.length" class="approval-grid">
            <article
              v-for="event in pendingEvents.slice(0, 4)"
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
          <div v-else class="empty-state compact-empty-state">
            <div>
              <BadgeCheck aria-hidden="true" />
              <h3>Queue is clear</h3>
              <p>There are no events waiting for approval.</p>
            </div>
          </div>
        </section>

        <aside class="admin-bento-side">
          <section class="panel">
            <div class="panel-heading">
              <div>
                <h2>Organizer applications</h2>
                <p>Review requests for event-management access.</p>
              </div>
              <NuxtLink class="text-link" to="/admin/organizers">View all</NuxtLink>
            </div>
            <div v-if="applications.length" class="event-list">
              <NuxtLink
                v-for="application in applications.slice(0, 4)"
                :key="application.id"
                class="event-list-row"
                to="/admin/organizers"
              >
                <div>
                  <h3>{{ application.organizationName }}</h3>
                  <p>{{ application.username }} · {{ application.organizationType.replaceAll("_", " ") }}</p>
                </div>
                <span class="status-badge status-pending_approval">Pending</span>
              </NuxtLink>
            </div>
            <div v-else class="empty-state compact-empty-state">
              <div>
                <UsersRound aria-hidden="true" />
                <h3>No pending applications</h3>
                <p>New organizer requests will appear here.</p>
              </div>
            </div>
          </section>

          <section class="panel reset-overview-card">
            <div class="panel-heading">
              <div>
                <h2>Password reset requests</h2>
                <p>Review account recovery requests before issuing a secure email link.</p>
              </div>
              <span class="status-badge status-pending_approval">{{ pendingResetCount }} pending</span>
            </div>
            <NuxtLink class="button button-secondary" to="/admin/users?tab=reset-requests">
              Open recovery queue
            </NuxtLink>
          </section>

          <section class="panel">
            <div class="panel-heading">
              <div>
                <h2>Campus sales</h2>
                <p>Revenue from paid and used ticket orders.</p>
              </div>
              <CircleDollarSign aria-hidden="true" />
            </div>
            <div v-if="reports.length" class="sales-list">
              <article
                v-for="report in reports.slice(0, 4)"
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
            <div v-else class="empty-state compact-empty-state">
              <p>Event revenue will appear here after ticket orders are paid.</p>
            </div>
          </section>

          <section class="panel">
            <div class="panel-heading">
              <div>
                <h2>Administration tools</h2>
                <p>Manage campus events and accounts.</p>
              </div>
            </div>
            <div class="quick-action-list">
              <NuxtLink class="quick-action" to="/admin/events">
                <CalendarDays aria-hidden="true" />
                <span>Manage all events</span>
              </NuxtLink>
              <NuxtLink class="quick-action" to="/admin/organizers">
                <UsersRound aria-hidden="true" />
                <span>Organizer applications</span>
              </NuxtLink>
              <NuxtLink class="quick-action" to="/admin/users">
                <UsersRound aria-hidden="true" />
                <span>Users and roles</span>
              </NuxtLink>
            </div>
          </section>
        </aside>
      </div>
    </div>
  </WorkspaceShell>
</template>
