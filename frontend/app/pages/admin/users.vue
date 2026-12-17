<script setup lang="ts">
import { Search, UsersRound, X } from "@lucide/vue";
import { apiMessage, useApi } from "~/composables/useApi";
import type {
  PasswordResetQueueItem,
  PasswordResetQueuePage,
  PasswordResetStatus,
  User,
  UserRole,
} from "~/types/api";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["SUPER_ADMIN"],
  breadcrumb: ["Student Affairs", "Users & Roles"],
});

interface ManagedUser extends User {
  active: boolean;
}

type RoleFilter = "ALL" | UserRole;
type StatusFilter = "ALL" | "ACTIVE" | "DEACTIVATED";

const api = useApi();
const auth = useAuth();
const route = useRoute();
const currentUser = await auth.currentUser();
const users = ref<ManagedUser[]>([]);
const roles = reactive<Record<string, UserRole>>({});
const searchText = ref(typeof route.query.q === "string" ? route.query.q : "");
const roleFilter = ref<RoleFilter>("ALL");
const statusFilter = ref<StatusFilter>("ALL");
const activeTab = ref(route.query.tab === "reset-requests" ? "reset-requests" : "users");
const resetQueue = ref<PasswordResetQueuePage | null>(null);
const resetStatus = ref<PasswordResetStatus | "ALL">("PENDING");
const resetSearch = ref("");
const resetPage = ref(0);
const resetLoading = ref(false);
const resetError = ref("");
const reviewingRequest = ref<string | null>(null);
let resetRequestId = 0;
const page = ref(1);
const pageSize = 15;
const error = ref("");
const notice = ref("");
const updating = ref<string | null>(null);
const creatingAdmin = ref(false);
const adminDraft = reactive({ username: "", email: "", password: "" });
const adminDialog = ref<HTMLDialogElement | null>(null);

function openAdminDialog() {
  adminDialog.value?.showModal();
}

function closeAdminDialog() {
  adminDialog.value?.close();
}

async function loadUsers() {
  error.value = "";
  try {
    users.value = await api.request<ManagedUser[]>("/api/users");
    for (const user of users.value) roles[user.id] = user.role;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load users.");
  }
}

await loadUsers();
if (activeTab.value === "reset-requests") await loadResetRequests();

watch(() => route.query.q, (query) => {
  searchText.value = typeof query === "string" ? query : "";
}, { immediate: true });

watch(() => route.query.tab, (tab) => {
  activeTab.value = tab === "reset-requests" ? "reset-requests" : "users";
  if (activeTab.value === "reset-requests") void loadResetRequests();
}, { immediate: false });

async function loadResetRequests() {
  const requestId = ++resetRequestId;
  resetLoading.value = true;
  resetError.value = "";
  const query = new URLSearchParams({
    page: String(resetPage.value),
    size: "15",
  });
  if (resetStatus.value !== "ALL") query.set("status", resetStatus.value);
  if (resetSearch.value.trim()) query.set("q", resetSearch.value.trim());
  try {
    const result = await api.request<PasswordResetQueuePage>(
      `/api/admin/password-reset-requests?${query.toString()}`,
    );
    if (requestId === resetRequestId) resetQueue.value = result;
  } catch (caught) {
    if (requestId === resetRequestId) {
      resetError.value = apiMessage(caught, "Unable to load password reset requests.");
    }
  } finally {
    if (requestId === resetRequestId) resetLoading.value = false;
  }
}

function selectTab(tab: "users" | "reset-requests") {
  activeTab.value = tab;
  if (tab === "reset-requests") {
    if (route.query.tab === tab) void loadResetRequests();
    else void navigateTo({ path: route.path, query: { ...route.query, tab } }, { replace: true });
  } else {
    const query = { ...route.query };
    delete query.tab;
    void navigateTo({ path: route.path, query }, { replace: true });
  }
}

watch([resetStatus, resetSearch], () => {
  resetPage.value = 0;
  if (activeTab.value === "reset-requests") void loadResetRequests();
});
watch(resetPage, () => {
  if (activeTab.value === "reset-requests") void loadResetRequests();
});

async function reviewResetRequest(
  request: PasswordResetQueueItem,
  action: "approve" | "reject",
) {
  const notes = window.prompt(
    action === "approve" ? "Optional review note:" : "Optional reason for rejection:",
    request.reviewNotes ?? "",
  );
  if (notes === null) return;
  if (!window.confirm(
    action === "approve"
      ? `Approve the password reset for ${request.email}? A one-hour reset link will be emailed.`
      : `Reject the password reset request for ${request.email}?`,
  )) return;
  resetError.value = "";
  reviewingRequest.value = request.id;
  try {
    await api.request<PasswordResetQueueItem>(
      `/api/admin/password-reset-requests/${request.id}/${action}`,
      { method: "PATCH", body: { notes: notes.trim() } },
    );
    notice.value = action === "approve"
      ? `A secure one-hour reset link was sent to ${request.email}.`
      : `The request for ${request.email} was rejected.`;
    await loadResetRequests();
  } catch (caught) {
    resetError.value = apiMessage(caught, `Unable to ${action} this request.`);
  } finally {
    reviewingRequest.value = null;
  }
}

async function createAdmin() {
  error.value = "";
  notice.value = "";
  creatingAdmin.value = true;
  try {
    const created = await api.request<User>("/api/users/admins", {
      method: "POST",
      body: { ...adminDraft },
    });
    users.value = [{ ...created, active: true }, ...users.value];
    roles[created.id] = created.role;
    Object.assign(adminDraft, { username: "", email: "", password: "" });
    notice.value = `Admin account created for ${created.email}. They must verify their email before signing in.`;
    closeAdminDialog();
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to create the admin account.");
  } finally {
    creatingAdmin.value = false;
  }
}

const filteredUsers = computed(() => {
  const query = searchText.value.trim().toLocaleLowerCase();
  return users.value.filter((user) => {
    const matchesText = !query
      || [user.fullName ?? "", user.username, user.email]
        .some((value) => value.toLocaleLowerCase().includes(query));
    const matchesRole = roleFilter.value === "ALL" || user.role === roleFilter.value;
    const matchesStatus = statusFilter.value === "ALL"
      || (statusFilter.value === "ACTIVE" ? user.active : !user.active);
    return matchesText && matchesRole && matchesStatus;
  });
});

const totalPages = computed(() => Math.max(1, Math.ceil(filteredUsers.value.length / pageSize)));
const pageUsers = computed(() => filteredUsers.value.slice((page.value - 1) * pageSize, page.value * pageSize));
const isOwnAdminAccount = (user: ManagedUser) =>
  user.id === currentUser?.id && user.role === "SUPER_ADMIN";

watch([searchText, roleFilter, statusFilter], () => {
  page.value = 1;
});
watch(totalPages, (pages) => {
  if (page.value > pages) page.value = pages;
});

async function updateRole(user: ManagedUser) {
  error.value = "";
  notice.value = "";
  updating.value = user.id;
  try {
    const updated = await api.request<ManagedUser>(`/api/users/${user.id}/role`, {
      method: "PATCH",
      body: { role: roles[user.id] },
    });
    users.value = users.value.map((entry) => entry.id === updated.id ? updated : entry);
    roles[updated.id] = updated.role;
    notice.value = `${updated.username}'s role was updated. They must sign in again.`;
  } catch (caught) {
    roles[user.id] = user.role;
    error.value = apiMessage(caught, "Unable to update this role.");
  } finally {
    updating.value = null;
  }
}

async function updateStatus(user: ManagedUser) {
  error.value = "";
  notice.value = "";
  updating.value = user.id;
  try {
    const updated = await api.request<ManagedUser>(`/api/users/${user.id}/status`, {
      method: "PATCH",
      body: { active: !user.active },
    });
    users.value = users.value.map((entry) => entry.id === updated.id ? updated : entry);
    notice.value = `${updated.username}'s account is now ${updated.active ? "active" : "deactivated"}.`;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to update this account status.");
  } finally {
    updating.value = null;
  }
}
</script>

<template>
  <WorkspaceShell
    title="Users and roles"
    eyebrow="Super admin"
    description="Search campus accounts, review access roles, and activate or deactivate accounts."
  >
    <template #actions>
      <button class="button" type="button" @click="openAdminDialog">
        <UsersRound aria-hidden="true" />
        Create admin
      </button>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice notice-success" role="status">{{ notice }}</p>

    <div class="admin-user-tabs" role="tablist" aria-label="User administration sections">
      <button
        id="users-tab"
        type="button"
        role="tab"
        :aria-selected="activeTab === 'users'"
        aria-controls="users-panel"
        :class="{ 'is-active': activeTab === 'users' }"
        @click="selectTab('users')"
      >Users &amp; roles</button>
      <button
        id="reset-requests-tab"
        type="button"
        role="tab"
        :aria-selected="activeTab === 'reset-requests'"
        aria-controls="reset-requests-panel"
        :class="{ 'is-active': activeTab === 'reset-requests' }"
        @click="selectTab('reset-requests')"
      >
        Password reset requests
        <span v-if="resetQueue?.pendingCount" class="tab-count">{{ resetQueue.pendingCount }}</span>
      </button>
    </div>

    <dialog
      ref="adminDialog"
      class="admin-create-dialog"
      aria-labelledby="create-admin-title"
      @click.self="closeAdminDialog"
    >
      <section class="panel admin-create-dialog-panel">
        <div class="panel-heading">
          <div>
            <p class="workspace-eyebrow">User management</p>
            <h2 id="create-admin-title">Add a campus administrator</h2>
            <p>They must verify their email before they can sign in.</p>
          </div>
          <button
            class="admin-dialog-close"
            type="button"
            aria-label="Close create admin dialog"
            @click="closeAdminDialog"
          >
            <X aria-hidden="true" />
          </button>
        </div>
        <form class="workspace-form admin-create-form" @submit.prevent="createAdmin">
          <label>
            Username
            <input
              v-model="adminDraft.username"
              autocomplete="off"
              minlength="3"
              maxlength="20"
              pattern="[A-Za-z0-9_]{3,20}"
              required
            />
          </label>
          <label>
            Email
            <input v-model="adminDraft.email" type="email" maxlength="150" required />
          </label>
          <label class="admin-create-password">
            Initial password
            <input
              v-model="adminDraft.password"
              type="password"
              autocomplete="new-password"
              minlength="8"
              maxlength="64"
              pattern="(?=.*[a-z])(?=.*[A-Z])(?=.*\d)[A-Za-z\d@$!%*?&#]{8,64}"
              required
            />
            <small>Use 8–64 characters with an uppercase letter, lowercase letter, and number.</small>
          </label>
          <div class="admin-create-dialog-actions">
            <button class="button button-secondary" type="button" @click="closeAdminDialog">
              Cancel
            </button>
            <button type="submit" :disabled="creatingAdmin">
              {{ creatingAdmin ? "Creating…" : "Create admin account" }}
            </button>
          </div>
        </form>
      </section>
    </dialog>

    <section v-if="activeTab === 'users'" id="users-panel" class="panel" role="tabpanel" aria-labelledby="users-tab">
      <div class="panel-heading">
        <div>
          <h2>Campus accounts</h2>
          <p>{{ filteredUsers.length }} matching account{{ filteredUsers.length === 1 ? "" : "s" }}</p>
        </div>
        <UsersRound aria-hidden="true" />
      </div>

      <div class="event-filter-bar user-filter-bar">
        <label class="event-search-filter search-with-icon">
          <Search aria-hidden="true" />
          <span class="visually-hidden">Search users</span>
          <input v-model="searchText" type="search" placeholder="Search name, username, or email" />
        </label>
        <label class="event-status-filter">
          <span>Role</span>
          <select v-model="roleFilter">
            <option value="ALL">All roles</option>
            <option value="ATTENDEE">Attendee</option>
            <option value="EVENT_ORGANIZER">Event Organizer</option>
            <option value="SUPER_ADMIN">Super Admin</option>
          </select>
        </label>
        <label class="event-status-filter">
          <span>Status</span>
          <select v-model="statusFilter">
            <option value="ALL">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="DEACTIVATED">Deactivated</option>
          </select>
        </label>
      </div>

      <div v-if="pageUsers.length" class="user-table-scroll">
        <table class="user-table">
          <thead>
            <tr>
              <th scope="col">User</th>
              <th scope="col">Status</th>
              <th scope="col">Role</th>
              <th scope="col">Actions</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="user in pageUsers" :key="user.id">
              <th scope="row">
                <div class="user-table-identity">
                  <span class="user-table-avatar" aria-hidden="true">
                    {{ user.username.slice(0, 1).toUpperCase() }}
                  </span>
                  <span>
                    <strong>{{ user.fullName || user.username }}</strong>
                    <small>{{ user.username }} · {{ user.email }}</small>
                  </span>
                </div>
              </th>
              <td>
                <span class="user-status-pill" :class="{ 'is-active': user.active }">
                  <span aria-hidden="true" />
                  {{ user.active ? "Active" : "Deactivated" }}
                </span>
              </td>
              <td>
                <select
                  v-model="roles[user.id]"
                  :aria-label="`Role for ${user.username}`"
                  :disabled="isOwnAdminAccount(user)"
                >
                  <option value="ATTENDEE">Attendee</option>
                  <option value="EVENT_ORGANIZER">Event Organizer</option>
                  <option value="SUPER_ADMIN">Super Admin</option>
                </select>
              </td>
              <td>
                <div class="user-table-actions">
                  <button
                    class="user-role-save"
                    type="button"
                    :disabled="updating === user.id || roles[user.id] === user.role || isOwnAdminAccount(user)"
                    @click="updateRole(user)"
                  >
                    {{ updating === user.id ? "Saving…" : "Save" }}
                  </button>
                  <button
                    class="button button-secondary"
                    type="button"
                    :disabled="updating === user.id || user.id === currentUser?.id"
                    @click="updateStatus(user)"
                  >
                    {{ user.active ? "Deactivate" : "Activate" }}
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-else class="empty-state">
        <div>
          <UsersRound aria-hidden="true" />
          <h3>No matching accounts</h3>
          <p>Adjust your search or filters to see other users.</p>
        </div>
      </div>

      <div v-if="filteredUsers.length" class="pagination-controls">
        <button
          class="button button-secondary"
          type="button"
          :disabled="page <= 1"
          @click="page -= 1"
        >
          Previous
        </button>
        <span>Page {{ page }} of {{ totalPages }}</span>
        <button
          class="button button-secondary"
          type="button"
          :disabled="page >= totalPages"
          @click="page += 1"
        >
          Next
        </button>
      </div>
    </section>

    <section
      v-else
      id="reset-requests-panel"
      class="panel reset-requests-panel"
      role="tabpanel"
      aria-labelledby="reset-requests-tab"
    >
      <div class="panel-heading">
        <div>
          <h2>Password recovery queue</h2>
          <p>
            {{ resetQueue?.pendingCount ?? 0 }} request{{ resetQueue?.pendingCount === 1 ? "" : "s" }}
            need review. Approved requests receive a one-time email link.
          </p>
        </div>
      </div>
      <p v-if="resetError" class="error" role="alert">
        {{ resetError }}
        <button class="text-link" type="button" @click="loadResetRequests">Retry</button>
      </p>
      <div class="event-filter-bar user-filter-bar">
        <label class="event-search-filter search-with-icon">
          <Search aria-hidden="true" />
          <span class="visually-hidden">Search password reset requests</span>
          <input v-model="resetSearch" type="search" placeholder="Search email, name, username, or note" />
        </label>
        <label class="event-status-filter">
          <span>Status</span>
          <select v-model="resetStatus">
            <option value="PENDING">Pending</option>
            <option value="APPROVED">Approved</option>
            <option value="REJECTED">Rejected</option>
            <option value="COMPLETED">Completed</option>
            <option value="EXPIRED">Expired</option>
            <option value="ALL">All requests</option>
          </select>
        </label>
      </div>
      <p v-if="resetLoading" class="loading-state" role="status">Loading reset requests…</p>
      <div v-else-if="resetQueue?.items.length" class="reset-request-list">
        <article v-for="request in resetQueue.items" :key="request.id" class="reset-request-card">
          <div class="reset-request-main">
            <div class="reset-request-heading">
              <div>
                <strong>{{ request.fullName || request.username }}</strong>
                <small>{{ request.username }} · {{ request.email }}</small>
              </div>
              <span class="status-badge" :class="`status-${request.status.toLowerCase()}`">
                {{ request.status }}
              </span>
            </div>
            <p v-if="request.reason" class="reset-request-reason">{{ request.reason }}</p>
            <small>
              Requested {{ new Date(request.requestedAt).toLocaleString() }}
              <template v-if="request.reviewerUsername"> · Reviewed by {{ request.reviewerUsername }}</template>
            </small>
            <small v-if="request.reviewNotes">Review note: {{ request.reviewNotes }}</small>
            <small v-if="request.tokenExpiresAt && request.status === 'APPROVED'">
              Link expires {{ new Date(request.tokenExpiresAt).toLocaleString() }}
            </small>
          </div>
          <div v-if="request.status === 'PENDING'" class="reset-request-actions">
            <button
              type="button"
              :disabled="reviewingRequest === request.id"
              @click="reviewResetRequest(request, 'approve')"
            >{{ reviewingRequest === request.id ? "Sending…" : "Approve & email link" }}</button>
            <button
              class="button button-danger"
              type="button"
              :disabled="reviewingRequest === request.id"
              @click="reviewResetRequest(request, 'reject')"
            >Reject</button>
          </div>
        </article>
      </div>
      <div v-else-if="!resetLoading" class="empty-state">
        <div>
          <UsersRound aria-hidden="true" />
          <h3>No matching reset requests</h3>
          <p>New eligible requests will appear here for review.</p>
        </div>
      </div>
      <div v-if="resetQueue?.items.length && (resetQueue.totalPages > 1)" class="pagination-controls">
        <button
          class="button button-secondary"
          type="button"
          :disabled="resetPage <= 0"
          @click="resetPage -= 1"
        >Previous</button>
        <span>Page {{ resetPage + 1 }} of {{ resetQueue.totalPages }}</span>
        <button
          class="button button-secondary"
          type="button"
          :disabled="resetPage + 1 >= resetQueue.totalPages"
          @click="resetPage += 1"
        >Next</button>
      </div>
    </section>
  </WorkspaceShell>
</template>
