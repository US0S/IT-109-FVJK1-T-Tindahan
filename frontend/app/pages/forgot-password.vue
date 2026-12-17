<script setup lang="ts">
import { apiMessage, useApi } from "~/composables/useApi";

definePageMeta({ middleware: "guest" });

const api = useApi();
const runtimeConfig = useRuntimeConfig();
const email = ref("");
const reason = ref("");
const captchaToken = ref("");
const captchaEnabled = String(runtimeConfig.public.captchaEnabled).toLowerCase() === "true";
const captchaSiteKey = runtimeConfig.public.captchaSiteKey;
const captchaProvider = runtimeConfig.public.captchaProvider;
const captchaWidget = ref<{ reset: () => void } | null>(null);
const error = ref("");
const notice = ref("");
const submitting = ref(false);

async function submit() {
  error.value = "";
  notice.value = "";
  if (captchaEnabled && !captchaToken.value) {
    error.value = "Complete the CAPTCHA verification.";
    return;
  }
  submitting.value = true;
  try {
    const result = await api.request<{ message: string }>("/api/auth/forgot-password", {
      method: "POST",
      body: {
        email: email.value.trim(),
        reason: reason.value.trim(),
        captchaToken: captchaToken.value,
      },
    });
    notice.value = result.message;
    captchaWidget.value?.reset();
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to submit your request.");
    captchaWidget.value?.reset();
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <AuthSplitLayout>
    <p class="workspace-eyebrow">Account recovery</p>
    <h1>Request a password reset</h1>
    <p class="subtitle">
      Submit your account email for Super Admin review. If the account is eligible, you’ll receive a secure reset link.
    </p>
    <form @submit.prevent="submit">
      <label>
        Account email
        <input
          v-model="email"
          type="email"
          autocomplete="email"
          maxlength="150"
          placeholder="you@campus.edu"
          required
        />
      </label>
      <label>
        Note for the administrator <span class="optional-label">(optional)</span>
        <textarea
          v-model="reason"
          maxlength="500"
          rows="3"
          placeholder="Add context that will help us review your request."
        />
      </label>
      <CaptchaWidget
        v-if="captchaEnabled"
        ref="captchaWidget"
        v-model="captchaToken"
        :site-key="captchaSiteKey"
        :provider="captchaProvider"
      />
      <p v-if="error" class="error" role="alert">{{ error }}</p>
      <p v-if="notice" class="notice notice-success" role="status">{{ notice }}</p>
      <button type="submit" :disabled="submitting">
        {{ submitting ? "Submitting…" : "Submit reset request" }}
      </button>
    </form>
    <p class="switch"><NuxtLink to="/login">Back to sign in</NuxtLink></p>
  </AuthSplitLayout>
</template>
