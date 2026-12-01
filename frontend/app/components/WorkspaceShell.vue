<script setup lang="ts">
import {
  Calendar,
  LayoutDashboard,
  LogOut,
  ReceiptText,
  ScanLine,
  ShieldCheck,
  Ticket,
} from "@lucide/vue";

defineProps<{
  title: string;
  description: string;
  eyebrow?: string;
}>();

const auth = useAuth();
const route = useRoute();
const user = computed(() => auth.user.value);
const roleLabel = computed(() => {
  if (user.value?.role === "SUPER_ADMIN") return "Administrator";
  if (user.value?.role === "EVENT_ORGANIZER") return "Event organizer";
  return "Attendee";
});
const navItems = computed(() => {
  const items = [
    { label: "Overview", to: "/dashboard", icon: LayoutDashboard },
    { label: "Events", to: "/events", icon: Calendar },
    { label: "Tickets", to: "/tickets", icon: Ticket },
    { label: "Transactions", to: "/transactions", icon: ReceiptText },
  ];

  if (user.value?.role === "EVENT_ORGANIZER") {
    items.push({ label: "Organizer tools", to: "/organizer", icon: ScanLine });
  }
  if (user.value?.role === "SUPER_ADMIN") {
    items.push({ label: "Administration", to: "/admin", icon: ShieldCheck });
  }
  return items;
});

async function logout() {
  await auth.logout();
  await navigateTo("/login");
}
</script>

<template>
  <div class="workspace-shell">
    <header class="workspace-header">
      <NuxtLink class="workspace-brand" to="/dashboard" aria-label="Campus Events home">
        <span class="workspace-brand-mark">
          <img class="workspace-logo-image" src="/campus-events-logo.jpg" alt="" />
        </span>
        <span>Campus Events</span>
      </NuxtLink>

      <nav class="workspace-nav" aria-label="Main navigation">
        <NuxtLink
          v-for="item in navItems"
          :key="item.to"
          :to="item.to"
          class="workspace-nav-link"
          :class="{ 'is-active': route.path === item.to }"
          :aria-current="route.path === item.to ? 'page' : undefined"
        >
          <component :is="item.icon" aria-hidden="true" />
          <span>{{ item.label }}</span>
        </NuxtLink>
      </nav>

      <div class="workspace-header-actions">
        <div class="workspace-profile">
          <span class="workspace-avatar">
            {{ user?.username?.slice(0, 1).toUpperCase() || "U" }}
          </span>
          <span class="workspace-profile-copy">
            <strong>{{ user?.username || "Campus member" }}</strong>
            <small>{{ roleLabel }}</small>
          </span>
        </div>
        <button class="workspace-logout" type="button" @click="logout">
          <LogOut aria-hidden="true" />
          <span>Sign out</span>
        </button>
      </div>
    </header>

    <div class="workspace-main">
      <header class="workspace-topbar">
        <p><span>Campus Events</span><b>/</b>{{ title }}</p>
        <slot name="top-actions" />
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
