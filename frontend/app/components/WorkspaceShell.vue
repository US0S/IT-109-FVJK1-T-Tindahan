<script setup lang="ts">
import {
  LogOut,
  Plus,
  UserRound,
} from "@lucide/vue";
import { useRoleNavigation } from "~/composables/useRoleNavigation";

const props = defineProps<{
  title: string;
  description: string;
  eyebrow?: string;
}>();

const auth = useAuth();
const route = useRoute();
const user = computed(() => auth.user.value);
const navigation = useRoleNavigation(computed(() => user.value?.role));
const activeNavigationPath = computed(() =>
  navigation.items.value
    .filter((item) => route.path === item.to || route.path.startsWith(`${item.to}/`))
    .sort((left, right) => right.to.length - left.to.length)[0]?.to,
);
const breadcrumbs = computed(() => {
  const value = route.meta.breadcrumb;
  return Array.isArray(value) ? value.map(String) : ["Workspace", props.title];
});
const createEventOpen = computed(
  () => route.path === "/organizer/events" && route.query.create === "1",
);
const createEventTarget = computed(() =>
  createEventOpen.value
    ? { path: "/organizer/events" }
    : { path: "/organizer/events", query: { create: "1" } },
);

async function logout() {
  await auth.logout();
  await navigateTo("/login");
}
</script>

<template>
  <div class="workspace-shell">
    <aside class="workspace-sidebar" aria-label="Workspace sidebar">
      <NuxtLink
        class="workspace-brand"
        :to="navigation.homeRoute.value"
        aria-label="Campus Events home"
      >
        <span class="workspace-brand-mark">
          <img class="workspace-logo-image" src="/campus-events-logo.jpg" alt="" />
        </span>
        <span>Campus Events</span>
      </NuxtLink>

      <nav class="workspace-nav" aria-label="Main navigation">
        <NuxtLink
          v-for="item in navigation.items.value"
          :key="item.to"
          :to="item.to"
          class="workspace-nav-link"
          :class="{ 'is-active': activeNavigationPath === item.to }"
          :aria-current="activeNavigationPath === item.to ? 'page' : undefined"
        >
          <component :is="item.icon" aria-hidden="true" />
          <span>{{ item.label }}</span>
        </NuxtLink>
      </nav>

      <div class="workspace-sidebar-footer">
        <NuxtLink class="workspace-profile" to="/profile">
          <span class="workspace-avatar">
            {{ user?.username?.slice(0, 1).toUpperCase() || "U" }}
          </span>
          <span class="workspace-profile-copy">
            <strong>{{ user?.username || "Campus member" }}</strong>
            <small>{{ navigation.roleLabel.value }}</small>
          </span>
          <UserRound class="workspace-profile-icon" aria-hidden="true" />
        </NuxtLink>
        <button class="workspace-logout" type="button" @click="logout">
          <LogOut aria-hidden="true" />
          <span>Sign out</span>
        </button>
      </div>
    </aside>

    <div class="workspace-main">
      <header class="workspace-topbar">
        <nav class="workspace-breadcrumbs" aria-label="Breadcrumb">
          <template v-for="(part, index) in breadcrumbs" :key="`${part}-${index}`">
            <span v-if="index" aria-hidden="true">/</span>
            <strong :aria-current="index === breadcrumbs.length - 1 ? 'page' : undefined">
              {{ part }}
            </strong>
          </template>
        </nav>

        <div class="workspace-topbar-actions">
          <NuxtLink
            v-if="navigation.canCreateEvent.value"
            class="button workspace-create-event"
            :to="createEventTarget"
          >
            <Plus aria-hidden="true" />
            {{ createEventOpen ? "Close form" : "Create event" }}
          </NuxtLink>
        </div>
      </header>

      <main class="workspace-content">
        <header class="workspace-page-heading">
          <div>
            <p v-if="eyebrow" class="workspace-eyebrow">{{ eyebrow }}</p>
            <h1>{{ title }}</h1>
            <p class="workspace-description">{{ description }}</p>
          </div>
          <div class="workspace-page-actions">
            <slot name="actions" />
          </div>
        </header>
        <slot />
      </main>
    </div>
  </div>
</template>
