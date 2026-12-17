<script setup lang="ts">
import { CircleCheck, Ticket } from "@lucide/vue";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["ATTENDEE"],
});

const route = useRoute();
const referenceId = typeof route.query.referenceId === "string" ? route.query.referenceId : "";
</script>

<template>
  <WorkspaceShell
    title="Payment confirmed"
    eyebrow="You're all set"
    description="Your ticket order has been marked paid after server-side payment verification."
  >
    <section class="panel payment-status-panel">
      <CircleCheck class="payment-status-icon" aria-hidden="true" />
      <h2>Your tickets are ready</h2>
      <p v-if="referenceId">Payment reference: {{ referenceId }}</p>
      <div class="payment-success-actions">
        <NuxtLink class="button" to="/tickets">
          <Ticket aria-hidden="true" />
          View tickets
        </NuxtLink>
        <NuxtLink class="button button-secondary" to="/transactions">
          View transaction history
        </NuxtLink>
      </div>
    </section>
  </WorkspaceShell>
</template>
