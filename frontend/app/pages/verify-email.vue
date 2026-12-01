<script setup lang="ts">
import { apiMessage } from "~/composables/useApi";

definePageMeta({ middleware: "guest" });

const route = useRoute();
const auth = useAuth();
const email = ref(typeof route.query.email === "string" ? route.query.email : "");
const token = ref(typeof route.query.token === "string" ? route.query.token : "");
const message = ref("");
const error = ref("");
const verifying = ref(false);
const resending = ref(false);

async function verify(tokenValue: string) {
  error.value = "";
  message.value = "";
  verifying.value = true;
  try {
    const result = await auth.verifyEmail(tokenValue);
    message.value = result.message;
    token.value = "";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to verify this email address.");
  } finally {
    verifying.value = false;
  }
}

async function resend() {
  error.value = "";
  message.value = "";
  resending.value = true;
  try {
    const result = await auth.resendVerification(email.value.trim());
    message.value = result.message;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to resend the verification link.");
  } finally {
    resending.value = false;
  }
}

onMounted(() => {
  if (token.value) void verify(token.value);
});
</script>

<template>
  <main class="auth-page">
    <section class="auth-card">
      <div class="brand">
        <span class="brand-mark"><img src="/campus-events-logo.jpg" alt="" /></span>
        <span>Campus Events</span>
      </div>
      <h1>Verify your email</h1>
      <p class="subtitle">
        Open the verification link we sent you to activate your account.
      </p>

      <p v-if="verifying" class="loading-state" role="status">Verifying your email…</p>
      <p v-if="message" class="notice notice-success" role="status">{{ message }}</p>
      <p v-if="error" class="error" role="alert">{{ error }}</p>

      <form class="workspace-form" @submit.prevent="resend">
        <label>
          Email address
          <input v-model="email" type="email" autocomplete="email" required />
        </label>
        <button type="submit" :disabled="resending || !email.trim()">
          {{ resending ? "Sending…" : "Resend verification link" }}
        </button>
      </form>

      <p class="switch"><NuxtLink to="/login">Return to sign in</NuxtLink></p>
    </section>
  </main>
</template>
