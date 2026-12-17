<script setup lang="ts">
import { apiMessage } from "~/composables/useApi";
import { emailPattern, passwordPattern, usernamePattern } from "~/utils/validation";

definePageMeta({ middleware: "guest" });

const auth = useAuth();
const runtimeConfig = useRuntimeConfig();
const username = ref("");
const email = ref("");
const password = ref("");
const role = ref<"ATTENDEE" | "EVENT_ORGANIZER">("ATTENDEE");
const googleClientAvailable = Boolean(runtimeConfig.public.googleClientId);
const error = ref("");
const loading = ref(false);
const captchaToken = ref("");
const captchaEnabled = String(runtimeConfig.public.captchaEnabled).toLowerCase() === "true";
const captchaSiteKey = runtimeConfig.public.captchaSiteKey;
const captchaProvider = runtimeConfig.public.captchaProvider;
const captchaWidget = ref<{ reset: () => void } | null>(null);

async function submit() {
  error.value = "";
  if (captchaEnabled && !captchaToken.value) {
    error.value = "Complete the CAPTCHA verification.";
    return;
  }
  if (!usernamePattern.test(username.value.trim())) {
    error.value =
      "Use a 3-20 character username or email address. Usernames can contain letters, numbers, and underscores.";
    captchaWidget.value?.reset();
    return;
  }
  if (!emailPattern.test(email.value.trim())) {
    error.value = "Enter a valid email address.";
    captchaWidget.value?.reset();
    return;
  }
  if (!passwordPattern.test(password.value)) {
    error.value =
      "Password must be 8-64 characters with uppercase, lowercase, and a number.";
    captchaWidget.value?.reset();
    return;
  }
  loading.value = true;
  try {
    await auth.register({
      username: username.value.trim(),
      email: email.value.trim(),
      password: password.value,
      role: role.value,
      captchaToken: captchaToken.value,
    });
    await navigateTo(`/verify-email?email=${encodeURIComponent(email.value.trim())}`);
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to create account.");
    captchaWidget.value?.reset();
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <AuthSplitLayout>
      <p class="workspace-eyebrow">Join the campus community</p>
      <h1>Create your account</h1>
      <p class="subtitle">Join the campus event community.</p>

      <form @submit.prevent="submit">
        <label>
          Username
          <input
            v-model="username"
            autocomplete="username"
            maxlength="20"
            placeholder="Username or short email"
            required
          />
        </label>
        <CaptchaWidget
          v-if="captchaEnabled"
          ref="captchaWidget"
          v-model="captchaToken"
          :site-key="captchaSiteKey"
          :provider="captchaProvider"
        />
        <label>
          Email
          <input
            v-model="email"
            type="email"
            autocomplete="email"
            placeholder="Email"
            required
          />
        </label>
        <label>
          Password
          <input
            v-model="password"
            type="password"
            autocomplete="new-password"
            placeholder="Password"
            required
          />
        </label>
        <label>
          Account role
          <select v-model="role">
            <option value="ATTENDEE">Attendee</option>
            <option value="EVENT_ORGANIZER">Event Organizer</option>
          </select>
        </label>
        <p v-if="error" class="error">{{ error }}</p>
        <button type="submit" :disabled="loading">
          {{ loading ? "Creating..." : "Create account" }}
        </button>
      </form>

      <div class="auth-divider"><span>or</span></div>
      <GoogleSignInButton v-if="googleClientAvailable" redirect-to="/dashboard" />
      <p class="switch">
        Already registered? <NuxtLink to="/login">Sign in</NuxtLink>
      </p>
  </AuthSplitLayout>
</template>
