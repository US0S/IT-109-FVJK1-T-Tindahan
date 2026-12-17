<script setup lang="ts">
import { BadgeCheck, CircleX, Search } from "@lucide/vue";
import { apiMessage, useApi } from "~/composables/useApi";
import type { OrganizationType } from "~/types/api";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["SUPER_ADMIN"],
  breadcrumb: ["Student Affairs", "Organizer applications"],
});

interface Application {
  id: string;
  userId: string;
  username: string;
  email: string;
  organizationName: string;
  organizationType: OrganizationType;
  positionTitle: string;
  studentOrEmployeeId: string;
  proofDocumentUrl: string | null;
  justification: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
  createdAt: string;
}

type ApplicationStatusFilter = "ALL" | Application["status"];

const api = useApi();
const route = useRoute();
const applications = ref<Application[]>([]);
const searchText = ref(typeof route.query.q === "string" ? route.query.q : "");
const reviewNotes = reactive<Record<string, string>>({});
const error = ref("");
const notice = ref("");
const updating = ref<string | null>(null);
const selectedStatus = ref<ApplicationStatusFilter>(route.query.q ? "ALL" : "PENDING");
const counts = computed(() => ({
  pending: applications.value.filter((application) => application.status === "PENDING").length,
  approved: applications.value.filter((application) => application.status === "APPROVED").length,
  rejected: applications.value.filter((application) => application.status === "REJECTED").length,
}));
const visibleApplications = computed(() => {
  const query = searchText.value.trim().toLocaleLowerCase();
  return applications.value.filter((application) => {
    const matchesStatus = selectedStatus.value === "ALL"
      || application.status === selectedStatus.value;
    const matchesSearch = !query || [
      application.organizationName,
      application.organizationType,
      application.positionTitle,
      application.username,
      application.email,
    ].some((value) => value.toLocaleLowerCase().includes(query));
    return matchesStatus && matchesSearch;
  });
});

watch(() => route.query.q, (query) => {
  searchText.value = typeof query === "string" ? query : "";
  selectedStatus.value = query ? "ALL" : "PENDING";
}, { immediate: true });

async function loadApplications() {
  error.value = "";
  try {
    applications.value = await api.request<Application[]>("/api/organizer-applications");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load organizer applications.");
  }
}

await loadApplications();

async function review(application: Application, decision: "approve" | "reject") {
  error.value = "";
  notice.value = "";
  updating.value = application.id;
  try {
    await api.request(`/api/organizer-applications/${application.id}/${decision}`, {
      method: "POST",
      body: { reviewNotes: reviewNotes[application.id]?.trim() || null },
    });
    notice.value = `${application.username}'s application was ${decision === "approve" ? "approved" : "rejected"}.`;
    await loadApplications();
  } catch (caught) {
    error.value = apiMessage(caught, `Unable to ${decision} this application.`);
  } finally {
    updating.value = null;
  }
}
</script>

<template>
  <WorkspaceShell
    title="Organizer applications"
    eyebrow="Super admin"
    description="Review student organization applications before granting event-management permissions."
  >
    <template #actions>
      <NuxtLink class="button button-secondary" to="/admin">
        <BadgeCheck aria-hidden="true" />
        Event approvals
      </NuxtLink>
    </template>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice notice-success" role="status">{{ notice }}</p>
    <div class="workspace-stack">
      <section class="metric-grid" aria-label="Organizer application totals">
        <article class="metric-card">
          <p class="metric-label">Pending applications</p>
          <p class="metric-value">{{ counts.pending }}</p>
        </article>
        <article class="metric-card">
          <p class="metric-label">Approved organizers</p>
          <p class="metric-value">{{ counts.approved }}</p>
        </article>
        <article class="metric-card">
          <p class="metric-label">Rejected applications</p>
          <p class="metric-value">{{ counts.rejected }}</p>
        </article>
      </section>
      <section class="panel application-filter-panel" aria-label="Filter organizer applications">
        <div class="event-filter-bar application-filter-bar">
          <div class="event-status-filter application-status-tabs" role="tablist" aria-label="Application status">
            <button
              v-for="status in ['ALL', 'PENDING', 'APPROVED', 'REJECTED'] as const"
              :key="status"
              class="button button-secondary"
              type="button"
              role="tab"
              :aria-selected="selectedStatus === status"
              @click="selectedStatus = status"
            >
              {{ status === "ALL" ? "All applications" : status }}
            </button>
          </div>
          <label class="event-search-filter search-with-icon">
            <Search aria-hidden="true" />
            <span class="visually-hidden">Search organizer applications</span>
            <input v-model="searchText" type="search" placeholder="Search organization, applicant, or email" />
          </label>
        </div>
      </section>
      <div v-if="visibleApplications.length" class="workspace-stack">
      <article
        v-for="application in visibleApplications"
        :key="application.id"
        class="panel organizer-application-card"
      >
        <div class="panel-heading">
          <div>
            <h2>{{ application.organizationName }}</h2>
            <p>{{ application.organizationType.replaceAll("_", " ") }} · {{ application.positionTitle }}</p>
          </div>
          <div class="application-card-meta">
            <span class="status-badge" :class="`status-${application.status.toLowerCase()}`">
              {{ application.status }}
            </span>
            <time :datetime="application.createdAt">
              {{ new Date(application.createdAt).toLocaleDateString() }}
            </time>
          </div>
        </div>
        <div class="application-details-grid">
          <p>
            <strong>Applicant</strong>
            <span>{{ application.username }} · {{ application.email }}</span>
          </p>
          <p>
            <strong>Campus ID</strong>
            <span>{{ application.studentOrEmployeeId }}</span>
          </p>
          <p class="application-justification">
            <strong>Justification</strong>
            <span>{{ application.justification }}</span>
          </p>
        </div>
        <p v-if="application.proofDocumentUrl" class="application-proof-link">
          <a class="text-link" :href="application.proofDocumentUrl" target="_blank" rel="noopener noreferrer">
            View proof document
          </a>
        </p>
        <div v-if="application.status === 'PENDING'" class="application-review-bar">
          <label class="application-review-notes">
            Review notes (optional)
            <textarea v-model="reviewNotes[application.id]" rows="2" maxlength="2000" />
          </label>
          <div class="approval-actions">
            <button
              type="button"
              :disabled="updating === application.id"
              @click="review(application, 'approve')"
            >
              <BadgeCheck aria-hidden="true" />
              {{ updating === application.id ? "Saving…" : "Approve & grant organizer role" }}
            </button>
            <button
              type="button"
              class="button-danger"
              :disabled="updating === application.id"
              @click="review(application, 'reject')"
            >
              <CircleX aria-hidden="true" />
              Reject
            </button>
          </div>
        </div>
      </article>
    </div>
      <section v-else class="empty-state">
        <div>
          <BadgeCheck aria-hidden="true" />
          <h2>No {{ selectedStatus === "ALL" ? "matching" : selectedStatus.toLowerCase() }} applications</h2>
          <p>Applications with this status will appear here.</p>
        </div>
      </section>
    </div>
  </WorkspaceShell>
</template>
