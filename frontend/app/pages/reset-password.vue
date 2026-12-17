<script setup lang="ts">
import { apiMessage, useApi } from "~/composables/useApi";
import { passwordPattern } from "~/utils/validation";

definePageMeta({ middleware: "guest" });

const api = useApi();
const route = useRoute();
const token = typeof route.query.token === "string" ? route.query.token : "";
const password = ref("");
const confirmPassword = ref("");
const loading = ref(true);
const validToken = ref(false);
const submitting = ref(false);
const error = ref("");

async function validateToken() {
  if (!token) {
    error.value = "This reset link is invalid or expired. Request a new one to continue.";
    loading.value = false;
    return;
  }
  try {
    const result = await api.request<{ valid: boolean }>("/api/auth/reset-password/validate?token="
      + encodeURIComponent(token));
    validToken.value = result.valid;
    if (!result.valid) error.value = "This reset link is invalid or expired. Request a new one to continue.";
  } catch (caught) {
    error.value = apiMessage(caught, "This reset link is invalid or expired. Request a new one to continue.");
  } finally {
    loading.value = false;
  }
}

await validateToken();

async function submit() {
  error.value = "";
  if (!passwordPattern.test(password.value)) {
    error.value = "Use 8–64 characters with uppercase, lowercase, and a number.";
    return;
  }
  if (password.value !== confirmPassword.value) {
    error.value = "The passwords do not match.";
    return;
  }
  submitting.value = true;
  try {
    await api.request("/api/auth/reset-password", {
      method: "POST",
      body: { token, newPassword: password.value },
    });
    await navigateTo("/login?reset=success");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to update your password.");
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <AuthSplitLayout>
    <p class="workspace-eyebrow">Account recovery</p>
    <h1>Choose a new password</h1>
    <p class="subtitle">Your one-time link expires after one hour.</p>
    <p v-if="loading" class="loading-state" role="status">Checking your reset link…</p>
    <form v-else-if="validToken" @submit.prevent="submit">
      <label>
        New password
        <input
          v-model="password"
          type="password"
          autocomplete="new-password"
          minlength="8"
          maxlength="64"
          required
        />
        <small>8–64 characters, including uppercase, lowercase, and a number.</small>
      </label>
      <label>
        Confirm new password
        <input
          v-model="confirmPassword"
          type="password"
          autocomplete="new-password"
          minlength="8"
          maxlength="64"
          required
        />
      </label>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <button type="submit" :disabled="submitting">
        {{ submitting ? "Updating…" : "Update password" }}
      </button>
    </form>
    <p v-else-if="error" class="error" role="alert">{{ error }}</p>
    <p class="switch">
      <NuxtLink v-if="!validToken && !loading" to="/forgot-password">Request another reset link</NuxtLink>
      <NuxtLink v-else to="/login">Back to sign in</NuxtLink>
    </p>
  </AuthSplitLayout>
</template>
