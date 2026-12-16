<script setup lang="ts">
import { apiMessage } from "~/composables/useApi";
import { emailPattern, passwordPattern, usernamePattern } from "~/utils/validation";

definePageMeta({ middleware: "guest" });

const auth = useAuth();
const username = ref("");
const email = ref("");
const password = ref("");
const role = ref<"ATTENDEE" | "EVENT_ORGANIZER">("ATTENDEE");
const googleClientAvailable = Boolean(useRuntimeConfig().public.googleClientId);
const error = ref("");
const loading = ref(false);

async function submit() {
  error.value = "";
  if (!usernamePattern.test(username.value.trim())) {
    error.value =
      "Use a 3-20 character username or email address. Usernames can contain letters, numbers, and underscores.";
    return;
  }
  if (!emailPattern.test(email.value.trim())) {
    error.value = "Enter a valid email address.";
    return;
  }
  if (!passwordPattern.test(password.value)) {
    error.value =
      "Password must be 8-64 characters with uppercase, lowercase, and a number.";
    return;
  }
  loading.value = true;
  try {
    await auth.register({
      username: username.value.trim(),
      email: email.value.trim(),
      password: password.value,
      role: role.value,
    });
    await navigateTo(`/verify-email?email=${encodeURIComponent(email.value.trim())}`);
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to create account.");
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
    </section>
  </main>
</template>
