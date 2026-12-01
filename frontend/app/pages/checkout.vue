<script setup lang="ts">
import { ArrowLeft, CreditCard, ShieldCheck } from "@lucide/vue";
import type { TicketOrder } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { usePayment } from "~/composables/usePayment";
import { formatCentavos } from "~/utils/currency";

definePageMeta({ middleware: "auth" });

const api = useApi();
const payment = usePayment();
const auth = useAuth();
const route = useRoute();
const user = await auth.currentUser();
const requestedOrderId = typeof route.query.orderId === "string" ? route.query.orderId : null;
const orders = ref<TicketOrder[]>([]);
const selectedIds = ref<string[]>([]);
const contactName = ref("");
const error = ref("");
const loading = ref(true);
const submitting = ref(false);

try {
  if (user?.role === "ATTENDEE") {
    const allOrders = await api.request<TicketOrder[]>("/api/ticket-orders");
    orders.value = allOrders.filter((order) => order.status === "UNPAID");
    if (requestedOrderId) {
      const requestedOrder = orders.value.find((order) => order.id === requestedOrderId);
      if (!requestedOrder) {
        error.value = "That reservation is not available for checkout.";
      } else if (!requestedOrder.pendingCheckout) {
        selectedIds.value = [requestedOrder.id];
      }
    } else {
      selectedIds.value = orders.value
        .filter((order) => !order.pendingCheckout)
        .slice(0, 25)
        .map((order) => order.id);
    }
  }
} catch (caught) {
  error.value = apiMessage(caught, "Unable to load your unpaid orders.");
} finally {
  loading.value = false;
}

const selectedOrders = computed(() =>
  orders.value.filter((order) => selectedIds.value.includes(order.id)),
);
const pendingCheckouts = computed(() => {
  const checkouts = new Map<string, NonNullable<TicketOrder["pendingCheckout"]>>();
  for (const order of orders.value) {
    if (order.pendingCheckout) {
      checkouts.set(order.pendingCheckout.referenceId, order.pendingCheckout);
    }
  }
  return [...checkouts.values()];
});
const totalInCentavos = computed(() =>
  selectedOrders.value.reduce(
    (total, order) => total + order.tier.priceInCentavos * order.quantity,
    0,
  ),
);

function toggleOrder(orderId: string, checked: boolean) {
  if (checked) {
    const order = orders.value.find((candidate) => candidate.id === orderId);
    if (order?.pendingCheckout) {
      error.value = "This reservation is already in a pending checkout. Resume that payment above.";
      return;
    }
    if (selectedIds.value.length >= 25) {
      error.value = "Checkout supports up to 25 orders at a time.";
      return;
    }
    selectedIds.value = [...selectedIds.value, orderId];
  } else {
    selectedIds.value = selectedIds.value.filter((id) => id !== orderId);
  }
  error.value = "";
}

async function beginCheckout() {
  error.value = "";
  if (contactName.value.trim().length < 2) {
    error.value = "Enter the name to use for your payment.";
    return;
  }
  submitting.value = true;
  try {
    const session = await payment.checkout(selectedIds.value, contactName.value.trim());
    if (!session.checkoutUrl) {
      throw new Error("The payment provider did not return a checkout link.");
    }
    window.location.assign(session.checkoutUrl);
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to start checkout.");
    submitting.value = false;
  }
}
</script>

<template>
  <WorkspaceShell
    title="Secure checkout"
    eyebrow="Ticket payment"
    description="Review your reservations and continue to Xendit's hosted sandbox payment page."
  >
    <template #actions>
      <NuxtLink class="button button-secondary" to="/tickets">
        <ArrowLeft aria-hidden="true" />
        Back to tickets
      </NuxtLink>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="loading-state">Loading your unpaid reservations…</p>
    <section v-else-if="user?.role !== 'ATTENDEE'" class="empty-state">
      <div>
        <CreditCard aria-hidden="true" />
        <h2>Checkout is for attendee accounts</h2>
        <p>Sign in as an attendee to pay for ticket reservations.</p>
      </div>
    </section>
    <section v-else-if="orders.length" class="checkout-layout">
      <div class="panel checkout-order-panel">
        <div class="panel-heading">
          <div>
            <h2>Order summary</h2>
            <p>Select the unpaid reservations to include.</p>
          </div>
          <span class="transaction-count">{{ selectedIds.length }} selected</span>
        </div>
        <div v-if="pendingCheckouts.length" class="checkout-existing-session">
          <strong>Existing pending payment</strong>
          <p>These reservations already belong to a checkout and can't be combined with a new one.</p>
          <NuxtLink
            v-for="checkout in pendingCheckouts"
            :key="checkout.referenceId"
            class="button button-secondary"
            :to="{
              path: '/payment/processing',
              query: { referenceId: checkout.referenceId },
            }"
          >
            Resume payment
          </NuxtLink>
        </div>
        <label v-for="order in orders" :key="order.id" class="checkout-order">
          <input
            type="checkbox"
            :checked="selectedIds.includes(order.id)"
            :disabled="Boolean(order.pendingCheckout)"
            @change="toggleOrder(order.id, ($event.target as HTMLInputElement).checked)"
          />
          <span class="checkout-order-copy">
            <strong>{{ order.tier.event.title }} · {{ order.tier.name }}</strong>
            <small v-if="order.pendingCheckout">Already included in an existing checkout.</small>
            <small v-else>{{ order.quantity }} ticket(s) · {{ formatCentavos(order.tier.priceInCentavos) }} each</small>
          </span>
          <strong>{{ formatCentavos(order.tier.priceInCentavos * order.quantity) }}</strong>
        </label>
      </div>

      <aside class="panel checkout-total-panel">
        <div class="panel-heading">
          <div>
            <h2>Payment details</h2>
            <p>Review before continuing.</p>
          </div>
        </div>
        <div class="checkout-contact-fields">
          <label>
            Full name
            <input
              v-model="contactName"
              name="contactName"
              autocomplete="name"
              maxlength="120"
              placeholder="Name for the payment"
              required
            />
          </label>
          <label>
            Contact email
            <input :value="user?.email ?? ''" type="email" autocomplete="email" readonly />
          </label>
        </div>
        <div class="checkout-contact">
          <span>Payment fee</span>
          <strong>Calculated by Xendit</strong>
        </div>
        <div class="checkout-total">
          <span>Total due</span>
          <strong>{{ formatCentavos(totalInCentavos) }}</strong>
        </div>
        <button
          type="button"
          :disabled="submitting || selectedIds.length === 0 || totalInCentavos <= 0 || contactName.trim().length < 2"
          @click="beginCheckout"
        >
          <CreditCard aria-hidden="true" />
          {{ submitting ? "Preparing checkout…" : "Continue to payment" }}
        </button>
        <p class="checkout-trust">
          <ShieldCheck aria-hidden="true" />
          Payment is processed by Xendit. Ticket orders become paid only after server verification.
        </p>
        <p v-if="totalInCentavos <= 0 && !pendingCheckouts.length" class="metric-note">
          Choose at least one paid reservation to continue.
        </p>
      </aside>
    </section>
    <section v-else class="empty-state">
      <div>
        <CreditCard aria-hidden="true" />
        <h2>No unpaid reservations</h2>
        <p>Reserve tickets for a published campus event before checking out.</p>
        <NuxtLink class="button" to="/events">Browse events</NuxtLink>
      </div>
    </section>
  </WorkspaceShell>
</template>
