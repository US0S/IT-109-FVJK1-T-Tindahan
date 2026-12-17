<script setup lang="ts">
import { apiMessage } from "~/composables/useApi";
import { getCspNonce } from "~/utils/cspNonce";

const props = withDefaults(defineProps<{ redirectTo?: string }>(), {
  redirectTo: "/dashboard",
});

const auth = useAuth();
const runtimeConfig = useRuntimeConfig();
const button = ref<HTMLElement | null>(null);
const error = ref("");
const loading = ref(false);

function loadGoogleIdentity(): Promise<void> {
  if (window.google) return Promise.resolve();
  return new Promise((resolve, reject) => {
    const existing = document.querySelector<HTMLScriptElement>(
      'script[src="https://accounts.google.com/gsi/client"]',
    );
    if (existing) {
      existing.addEventListener("load", () => resolve(), { once: true });
      existing.addEventListener("error", () => reject(new Error("Google sign-in failed to load.")), { once: true });
      return;
    }
    const script = document.createElement("script");
    script.src = "https://accounts.google.com/gsi/client";
    script.async = true;
    script.defer = true;
    const nonce = getCspNonce();
    if (nonce) script.nonce = nonce;
    script.onload = () => resolve();
    script.onerror = () => reject(new Error("Google sign-in failed to load."));
    document.head.appendChild(script);
  });
}

onMounted(async () => {
  const clientId = runtimeConfig.public.googleClientId;
  if (!clientId) {
    error.value = "Google sign-in is not configured.";
    return;
  }
  try {
    await loadGoogleIdentity();
    if (!window.google || !button.value) {
      throw new Error("Google sign-in is unavailable.");
    }
    window.google.accounts.id.initialize({
      client_id: clientId,
      callback: async ({ credential }) => {
        error.value = "";
        loading.value = true;
        try {
          await auth.googleLogin(credential);
          await navigateTo(props.redirectTo);
        } catch (caught) {
          error.value = apiMessage(caught, "Unable to sign in with Google.");
        } finally {
          loading.value = false;
        }
      },
    });
    window.google.accounts.id.renderButton(button.value, {
      theme: "outline",
      size: "large",
      text: "continue_with",
      shape: "rectangular",
      width: Math.min(360, Math.floor(button.value.getBoundingClientRect().width)),
    });
  } catch (caught) {
    error.value = caught instanceof Error ? caught.message : "Unable to load Google sign-in.";
  }
});
</script>

<template>
  <div class="google-sign-in">
    <div ref="button" class="google-sign-in-button" />
    <p v-if="loading" class="metric-note" role="status">Signing in with Google…</p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
  </div>
</template>
