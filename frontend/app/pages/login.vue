<script setup lang="ts">
definePageMeta({ middleware: "guest" });
import { getSafeRedirectPath } from "~/utils/redirect";
import { apiMessage } from "~/composables/useApi";

const auth = useAuth();
const route = useRoute();
const email = ref("");
const password = ref("");
const redirectTo = getSafeRedirectPath(route.query.redirect);
const googleClientAvailable = Boolean(useRuntimeConfig().public.googleClientId);
const error = ref("");
const loading = ref(false);

async function submit() {
  error.value = "";
  loading.value = true;
  try {
    await auth.login({ email: email.value.trim(), password: password.value });
    await navigateTo(redirectTo);
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to log in.");
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <main class="auth-page">
    <section class="auth-card">
      <div class="brand">
        <span class="brand-mark">
          <img src="/campus-events-logo.jpg" alt="" />
        </span>
        <span>Campus Events</span>
      </div>
      <h1>Welcome back</h1>
      <p class="subtitle">Sign in to manage or discover campus events.</p>

      <form @submit.prevent="submit">
        <label>
          Email
          <input v-model="email" type="email" autocomplete="email" placeholder="Email used to register" required />
        </label>
        <label>
          Password
          <input v-model="password" type="password" autocomplete="current-password" placeholder="Enter your password" required />
        </label>
        <p v-if="error" class="error">{{ error }}</p>
        <button type="submit" :disabled="loading">{{ loading ? "Signing in..." : "Sign in" }}</button>
      </form>

      <div class="auth-divider"><span>or</span></div>
      <GoogleSignInButton v-if="googleClientAvailable" :redirect-to="redirectTo" />
      <p class="switch">No account? <NuxtLink to="/register">Create one</NuxtLink></p>
    </section>
  </main>
</template>
