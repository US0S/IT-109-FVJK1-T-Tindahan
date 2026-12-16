<script setup lang="ts">
import { Search, UsersRound, X } from "@lucide/vue";
import { apiMessage, useApi } from "~/composables/useApi";
import type { User, UserRole } from "~/types/api";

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

watch(() => route.query.q, (query) => {
  searchText.value = typeof query === "string" ? query : "";
}, { immediate: true });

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

    <section class="panel">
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

      <div v-if="pageUsers.length" class="sales-list">
        <article v-for="user in pageUsers" :key="user.id" class="sales-row user-role-row">
          <div class="user-account-copy">
            <strong>{{ user.fullName || user.username }}</strong>
            <small>{{ user.username }} · {{ user.email }}</small>
            <small>{{ user.active ? "Active" : "Deactivated" }}</small>
          </div>
          <div class="user-role-actions">
            <select
              v-model="roles[user.id]"
              :aria-label="`Role for ${user.username}`"
              :disabled="isOwnAdminAccount(user)"
            >
              <option value="ATTENDEE">Attendee</option>
              <option value="EVENT_ORGANIZER">Event Organizer</option>
              <option value="SUPER_ADMIN">Super Admin</option>
            </select>
            <button
              class="user-role-save"
              type="button"
              :disabled="updating === user.id || roles[user.id] === user.role || isOwnAdminAccount(user)"
              @click="updateRole(user)"
            >
              {{ updating === user.id ? "Saving…" : "Save role" }}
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
        </article>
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
  </WorkspaceShell>
</template>
