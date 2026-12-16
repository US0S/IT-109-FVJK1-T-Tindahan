<script setup lang="ts">
definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["SUPER_ADMIN"],
});

await navigateTo("/admin", { replace: true });
</script>

<template>
  <p class="loading-state">Opening administration dashboard…</p>
</template>
