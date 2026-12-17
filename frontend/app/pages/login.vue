<script setup lang="ts">
definePageMeta({ middleware: "guest" });
import { getSafeRedirectPath } from "~/utils/redirect";
import { apiMessage } from "~/composables/useApi";

const auth = useAuth();
const route = useRoute();
const runtimeConfig = useRuntimeConfig();
const email = ref("");
const password = ref("");
const redirectTo = getSafeRedirectPath(route.query.redirect);
const googleClientAvailable = Boolean(runtimeConfig.public.googleClientId);
const error = ref("");
const loading = ref(false);
const captchaToken = ref("");
const captchaEnabled = String(runtimeConfig.public.captchaEnabled).toLowerCase() === "true";
const captchaSiteKey = runtimeConfig.public.captchaSiteKey;
const captchaProvider = runtimeConfig.public.captchaProvider;
const captchaWidget = ref<{ reset: () => void } | null>(null);
const resetComplete = route.query.reset === "success";

async function submit() {
  error.value = "";
  if (captchaEnabled && !captchaToken.value) {
    error.value = "Complete the CAPTCHA verification.";
    return;
  }
  loading.value = true;
  try {
    await auth.login({ email: email.value.trim(), password: password.value, captchaToken: captchaToken.value });
    await navigateTo(redirectTo);
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to log in.");
    captchaWidget.value?.reset();
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <AuthSplitLayout>
      <p class="workspace-eyebrow">Campus Events</p>
      <h1>Welcome back</h1>
      <p class="subtitle">Sign in to manage or discover campus events.</p>

      <p v-if="resetComplete" class="notice notice-success" role="status">
        Your password was updated. Sign in with your new password.
      </p>
      <form @submit.prevent="submit">
        <label>
          Email
          <input v-model="email" type="email" autocomplete="email" placeholder="Email used to register" required />
        </label>
        <label>
          Password
          <input v-model="password" type="password" autocomplete="current-password" placeholder="Enter your password" required />
        </label>
        <NuxtLink class="auth-inline-link" to="/forgot-password">Forgot password?</NuxtLink>
        <CaptchaWidget
          v-if="captchaEnabled"
          ref="captchaWidget"
          v-model="captchaToken"
          :site-key="captchaSiteKey"
          :provider="captchaProvider"
        />
        <p v-if="error" class="error">{{ error }}</p>
        <button type="submit" :disabled="loading">{{ loading ? "Signing in..." : "Sign in" }}</button>
      </form>

      <div class="auth-divider"><span>or</span></div>
      <GoogleSignInButton v-if="googleClientAvailable" :redirect-to="redirectTo" />
      <p class="switch">No account? <NuxtLink to="/register">Create one</NuxtLink></p>
  </AuthSplitLayout>
</template>
