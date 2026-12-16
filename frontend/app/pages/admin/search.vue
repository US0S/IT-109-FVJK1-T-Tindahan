<script setup lang="ts">
import { ArrowUpRight, BadgeCheck, CalendarDays, Search, UsersRound } from "@lucide/vue";
import type { CampusEvent, OrganizationType, User } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["SUPER_ADMIN"],
  breadcrumb: ["Student Affairs", "Search"],
});

interface ManagedUser extends User {
  active: boolean;
}

interface Application {
  id: string;
  username: string;
  email: string;
  organizationName: string;
  organizationType: OrganizationType;
  status: "PENDING" | "APPROVED" | "REJECTED";
}

const api = useApi();
const route = useRoute();
const query = computed(() => typeof route.query.q === "string" ? route.query.q.trim() : "");
const events = ref<CampusEvent[]>([]);
const users = ref<ManagedUser[]>([]);
const applications = ref<Application[]>([]);
const error = ref("");
const loading = ref(true);

async function loadSearchData() {
  error.value = "";
  const [eventResult, userResult, applicationResult] = await Promise.allSettled([
    api.request<CampusEvent[]>("/api/campus-events"),
    api.request<ManagedUser[]>("/api/users"),
    api.request<Application[]>("/api/organizer-applications"),
  ]);
  const failures: string[] = [];

  if (eventResult.status === "fulfilled") events.value = eventResult.value;
  else failures.push(`Events: ${apiMessage(eventResult.reason, "Unable to search events.")}`);
  if (userResult.status === "fulfilled") users.value = userResult.value;
  else failures.push(`Users: ${apiMessage(userResult.reason, "Unable to search users.")}`);
  if (applicationResult.status === "fulfilled") applications.value = applicationResult.value;
  else failures.push(`Applications: ${apiMessage(applicationResult.reason, "Unable to search applications.")}`);
  error.value = failures.join(" ");
  loading.value = false;
}

await loadSearchData();

function matches(values: Array<string | null | undefined>) {
  const needle = query.value.toLocaleLowerCase();
  return Boolean(needle) && values.some((value) => value?.toLocaleLowerCase().includes(needle));
}

const matchingEvents = computed(() => events.value
  .filter((event) => matches([event.title, event.description, event.venue, event.organizer?.username]))
  .slice(0, 5));
const matchingUsers = computed(() => users.value
  .filter((user) => matches([user.fullName, user.username, user.email]))
  .slice(0, 5));
const matchingApplications = computed(() => applications.value
  .filter((application) => matches([
    application.organizationName,
    application.organizationType,
    application.username,
    application.email,
  ]))
  .slice(0, 5));
</script>

<template>
  <WorkspaceShell
    title="Search administration"
    eyebrow="Super admin"
    description="Search across campus events, user accounts, and organizer applications."
  >
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="loading-state">Searching administration records…</p>
    <template v-else-if="query">
      <p class="search-results-summary">
        Results for <strong>“{{ query }}”</strong>
      </p>
      <div class="admin-search-grid">
        <section class="panel">
          <div class="panel-heading">
            <div>
              <h2>Events</h2>
              <p>{{ matchingEvents.length }} matching event{{ matchingEvents.length === 1 ? "" : "s" }}</p>
            </div>
            <CalendarDays aria-hidden="true" />
          </div>
          <div v-if="matchingEvents.length" class="search-result-list">
            <NuxtLink
              v-for="event in matchingEvents"
              :key="event.id"
              class="search-result-row"
              :to="{ path: '/admin/events', query: { q: query } }"
            >
              <span>
                <strong>{{ event.title }}</strong>
                <small>{{ event.venue }} · {{ event.organizer?.username ?? "Organizer" }}</small>
              </span>
              <span class="status-badge" :class="`status-${event.status.toLowerCase()}`">
                {{ event.status.replaceAll("_", " ") }}
              </span>
            </NuxtLink>
          </div>
          <div v-else class="empty-state compact-empty-state">
            <p>No events match this search.</p>
          </div>
          <NuxtLink class="text-link" :to="{ path: '/admin/events', query: { q: query } }">
            Open event results <ArrowUpRight aria-hidden="true" />
          </NuxtLink>
        </section>

        <section class="panel">
          <div class="panel-heading">
            <div>
              <h2>Users</h2>
              <p>{{ matchingUsers.length }} matching account{{ matchingUsers.length === 1 ? "" : "s" }}</p>
            </div>
            <UsersRound aria-hidden="true" />
          </div>
          <div v-if="matchingUsers.length" class="search-result-list">
            <NuxtLink
              v-for="user in matchingUsers"
              :key="user.id"
              class="search-result-row"
              :to="{ path: '/admin/users', query: { q: query } }"
            >
              <span>
                <strong>{{ user.fullName || user.username }}</strong>
                <small>{{ user.username }} · {{ user.email }}</small>
              </span>
              <span class="status-badge">{{ user.role.replaceAll("_", " ") }}</span>
            </NuxtLink>
          </div>
          <div v-else class="empty-state compact-empty-state">
            <p>No users match this search.</p>
          </div>
          <NuxtLink class="text-link" :to="{ path: '/admin/users', query: { q: query } }">
            Open user results <ArrowUpRight aria-hidden="true" />
          </NuxtLink>
        </section>

        <section class="panel">
          <div class="panel-heading">
            <div>
              <h2>Organizer applications</h2>
              <p>{{ matchingApplications.length }} matching application{{ matchingApplications.length === 1 ? "" : "s" }}</p>
            </div>
            <BadgeCheck aria-hidden="true" />
          </div>
          <div v-if="matchingApplications.length" class="search-result-list">
            <NuxtLink
              v-for="application in matchingApplications"
              :key="application.id"
              class="search-result-row"
              :to="{ path: '/admin/organizers', query: { q: query } }"
            >
              <span>
                <strong>{{ application.organizationName }}</strong>
                <small>{{ application.username }} · {{ application.email }}</small>
              </span>
              <span class="status-badge">{{ application.status }}</span>
            </NuxtLink>
          </div>
          <div v-else class="empty-state compact-empty-state">
            <p>No organizer applications match this search.</p>
          </div>
          <NuxtLink class="text-link" :to="{ path: '/admin/organizers', query: { q: query } }">
            Open application results <ArrowUpRight aria-hidden="true" />
          </NuxtLink>
        </section>
      </div>
    </template>
    <section v-else class="panel empty-state compact-empty-state">
      <div>
        <Search aria-hidden="true" />
        <h2>Search your workspace</h2>
        <p>Enter a name, event, venue, or organization in the search bar above.</p>
      </div>
    </section>
  </WorkspaceShell>
</template>
