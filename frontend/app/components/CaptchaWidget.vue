<script setup lang="ts">
import { loadGoogleRecaptcha } from "~/utils/googleRecaptcha";

const props = defineProps<{
  siteKey: string;
  provider: string;
}>();
const token = defineModel<string>({ default: "" });

const container = ref<HTMLDivElement | null>(null);
const error = ref("");
const loading = ref(false);
const recaptcha = shallowRef<GoogleRecaptcha | null>(null);
const widgetId = ref<number | null>(null);
let disposed = false;

async function initialize() {
  error.value = "";
  token.value = "";
  if (loading.value || widgetId.value !== null) return;

  if (!["google-recaptcha-v2", "recaptcha_v2"].includes(props.provider.toLowerCase())) {
    error.value = "CAPTCHA provider is not configured for Google reCAPTCHA v2.";
    console.warn("[CAPTCHA] Unsupported provider configured for the CAPTCHA widget.");
    return;
  }
  if (!props.siteKey.trim()) {
    error.value = "CAPTCHA is enabled but its site key is missing.";
    console.warn("[CAPTCHA] Set NUXT_PUBLIC_CAPTCHA_SITE_KEY in the local environment.");
    return;
  }

  loading.value = true;
  try {
    await nextTick();
    const api = await loadGoogleRecaptcha();
    if (disposed || !container.value) return;
    recaptcha.value = api;
    widgetId.value = api.render(container.value, {
      sitekey: props.siteKey,
      callback: (responseToken) => {
        token.value = responseToken;
        error.value = "";
      },
      "expired-callback": () => {
        token.value = "";
      },
      "error-callback": () => {
        token.value = "";
        error.value = "CAPTCHA could not connect. Check your connection and retry.";
      },
    });
  } catch (cause) {
    error.value = "CAPTCHA could not initialize. Check your connection and retry.";
    console.warn("[CAPTCHA] Widget initialization failed.", cause);
  } finally {
    loading.value = false;
  }
}

function reset() {
  token.value = "";
  if (widgetId.value !== null) {
    recaptcha.value?.reset(widgetId.value);
  }
}

function retry() {
  error.value = "";
  if (widgetId.value !== null) {
    reset();
    return;
  }
  void initialize();
}

onMounted(() => {
  void initialize();
});

onBeforeUnmount(() => {
  disposed = true;
  reset();
  container.value?.replaceChildren();
  widgetId.value = null;
  recaptcha.value = null;
});

defineExpose({ reset });
</script>

<template>
  <div class="captcha-widget">
    <ClientOnly>
      <div ref="container" class="captcha-widget-container" />
      <template #fallback>
        <p class="captcha-status" role="status">Loading CAPTCHA…</p>
      </template>
    </ClientOnly>
    <p v-if="loading" class="captcha-status" role="status">Loading CAPTCHA…</p>
    <div v-if="error" class="captcha-error" role="alert">
      <span>{{ error }}</span>
      <button type="button" class="captcha-retry" :disabled="loading" @click="retry">
        {{ loading ? "Retrying…" : "Retry CAPTCHA" }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.captcha-widget {
  display: grid;
  gap: 0.5rem;
  justify-items: start;
}

.captcha-status,
.captcha-error {
  margin: 0;
  font-size: 0.875rem;
}

.captcha-error {
  display: grid;
  gap: 0.5rem;
  color: #9c2541;
}

.captcha-retry {
  width: fit-content;
}
</style>
