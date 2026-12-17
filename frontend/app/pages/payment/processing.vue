<script setup lang="ts">
import { CircleCheck, CircleX, RefreshCw } from "@lucide/vue";
import type { PaymentSession } from "~/types/api";
import { apiMessage } from "~/composables/useApi";
import { usePayment } from "~/composables/usePayment";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["ATTENDEE"],
});

const route = useRoute();
const payment = usePayment();
const referenceId = typeof route.query.referenceId === "string" ? route.query.referenceId : "";
const session = ref<PaymentSession | null>(null);
const error = ref("");
const loading = ref(true);
const syncing = ref(false);
const attempts = ref(0);
let timer: ReturnType<typeof setInterval> | undefined;

async function refresh(forceSync = false) {
  if (!referenceId || syncing.value) return;
  syncing.value = true;
  error.value = "";
  try {
    session.value = forceSync
      ? await payment.sync(referenceId)
      : await payment.get(referenceId);
    if (session.value.status === "PAID") {
      if (timer) clearInterval(timer);
      await navigateTo(`/payment/success?referenceId=${encodeURIComponent(referenceId)}`);
    }
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to check payment status.");
  } finally {
    attempts.value += 1;
    loading.value = false;
    syncing.value = false;
  }
}

onMounted(() => {
  if (!referenceId) {
    error.value = "The payment reference is missing.";
    loading.value = false;
    return;
  }
  void refresh(true);
  timer = setInterval(() => {
    if (
      attempts.value >= 60
      || session.value?.status === "EXPIRED"
      || session.value?.status === "FAILED"
      || session.value?.status === "REFUND_REQUIRED"
    ) {
      if (timer) clearInterval(timer);
      return;
    }
    void refresh(attempts.value > 0 && attempts.value % 6 === 0);
  }, 5000);
});

onUnmounted(() => {
  if (timer) clearInterval(timer);
});

const isTerminalFailure = computed(() =>
  session.value?.status === "EXPIRED"
  || session.value?.status === "FAILED"
  || session.value?.status === "CANCELLED"
  || session.value?.status === "REFUND_REQUIRED"
);
</script>

<template>
  <WorkspaceShell
    title="Payment status"
    eyebrow="Secure checkout"
    description="Your order is updated only after the backend verifies the Xendit invoice."
  >
    <section class="panel payment-status-panel">
      <template v-if="isTerminalFailure">
        <CircleX class="payment-status-icon payment-status-failed" aria-hidden="true" />
        <h2>{{ session?.status === "REFUND_REQUIRED" ? "Payment needs manual review" : "Payment was not completed" }}</h2>
        <p v-if="session?.status === 'REFUND_REQUIRED'">
          The provider reported a completed payment that needs manual review. Check your Tickets page for the reservation status, and contact support with the reference below before trying to pay again.
          <strong>{{ session.referenceId }}</strong>
        </p>
        <p v-else>Your reservation expired. Browse events to make a new reservation.</p>
        <NuxtLink v-if="session?.status !== 'REFUND_REQUIRED'" class="button" to="/events">Browse events</NuxtLink>
      </template>
      <template v-else>
        <CircleCheck class="payment-status-icon" aria-hidden="true" />
        <h2>{{ loading ? "Checking payment…" : "Waiting for payment confirmation" }}</h2>
        <p v-if="session">
          Reference {{ session.referenceId }} · {{ formatCentavos(session.amountInCentavos) }}
        </p>
        <p v-else-if="!loading && !error">
          Please wait while we confirm your transaction.
        </p>
        <p v-if="error" class="error" role="alert">{{ error }}</p>
        <a
          v-if="session?.status === 'PENDING' && session.checkoutUrl"
          class="button"
          :href="session.checkoutUrl"
        >
          Continue to payment
        </a>
        <button type="button" class="button button-secondary" :disabled="syncing" @click="refresh(true)">
          <RefreshCw aria-hidden="true" />
          {{ syncing ? "Checking…" : "Check payment status" }}
        </button>
      </template>
    </section>
  </WorkspaceShell>
</template>
