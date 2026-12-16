<script setup lang="ts">
definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["EVENT_ORGANIZER"],
});

await navigateTo("/organizer", { replace: true });
</script>

<template>
  <p class="loading-state">Opening organizer dashboard…</p>
</template>
