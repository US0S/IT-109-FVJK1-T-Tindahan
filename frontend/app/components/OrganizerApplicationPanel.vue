<script setup lang="ts">
import { apiMessage, useApi } from "~/composables/useApi";
import type { OrganizationType } from "~/types/api";

interface Application {
  id: string;
  organizationName: string;
  organizationType: OrganizationType;
  positionTitle: string;
  status: "PENDING" | "APPROVED" | "REJECTED";
  reviewNotes: string | null;
  createdAt: string;
}

const api = useApi();
const runtimeConfig = useRuntimeConfig();
const application = ref<Application | null>(null);
const organizationName = ref("");
const organizationType = ref<OrganizationType>("USG");
const positionTitle = ref("");
const studentOrEmployeeId = ref("");
const proofDocumentUrl = ref("");
const justification = ref("");
const loading = ref(true);
const submitting = ref(false);
const error = ref("");
const notice = ref("");
const captchaToken = ref("");
const captchaEnabled = String(runtimeConfig.public.captchaEnabled).toLowerCase() === "true";
const captchaSiteKey = runtimeConfig.public.captchaSiteKey;
const captchaProvider = runtimeConfig.public.captchaProvider;
const captchaWidget = ref<{ reset: () => void } | null>(null);

async function loadApplication() {
  try {
    const records = await api.request<Application[]>("/api/organizer-applications/mine");
    application.value = records[0] ?? null;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load your organizer application.");
  } finally {
    loading.value = false;
  }
}

await loadApplication();

async function submit() {
  error.value = "";
  notice.value = "";
  if (captchaEnabled && !captchaToken.value) {
    error.value = "Complete the CAPTCHA verification.";
    return;
  }
  submitting.value = true;
  try {
    application.value = await api.request<Application>("/api/organizer-applications", {
      method: "POST",
      body: {
        organizationName: organizationName.value.trim(),
        organizationType: organizationType.value,
        positionTitle: positionTitle.value.trim(),
        studentOrEmployeeId: studentOrEmployeeId.value.trim(),
        proofDocumentUrl: proofDocumentUrl.value.trim(),
        justification: justification.value.trim(),
        captchaToken: captchaToken.value,
      },
    });
    notice.value = "Your organizer application has been submitted for review.";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to submit your application.");
    captchaWidget.value?.reset();
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <section class="panel">
    <div class="panel-heading">
      <div>
        <h2>Apply as an Event Organizer</h2>
        <p>Applications are reviewed by Student Affairs before organizer access is granted.</p>
      </div>
    </div>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice notice-success" role="status">{{ notice }}</p>
    <p v-if="loading" class="loading-state">Loading your application…</p>
    <template v-else-if="application?.status === 'PENDING'">
      <p class="notice" role="status">
        Your application for {{ application.organizationName }} is pending review.
      </p>
    </template>
    <template v-else-if="application?.status === 'APPROVED'">
      <p class="notice notice-success" role="status">
        Your application was approved. Sign in again to activate your organizer access.
      </p>
    </template>
    <template v-else>
      <p v-if="application?.status === 'REJECTED'" class="notice" role="status">
        Your last application was rejected. You may apply again after addressing the reviewer’s feedback:
        {{ application.reviewNotes || "No notes were provided." }}
      </p>
      <form class="workspace-form organizer-application-form" @submit.prevent="submit">
        <CaptchaWidget
          v-if="captchaEnabled"
          ref="captchaWidget"
          v-model="captchaToken"
          :site-key="captchaSiteKey"
          :provider="captchaProvider"
        />
        <label>
          Organization name
          <input v-model="organizationName" maxlength="150" required />
        </label>
        <label>
          Organization type
          <select v-model="organizationType">
            <option value="USG">University Student Government (USG)</option>
            <option value="LCO">Local Chapter Organization (LCO)</option>
            <option value="COLLEGE_COUNCIL">College Council</option>
            <option value="SPECIAL_INTEREST">Special Interest</option>
          </select>
        </label>
        <label>
          Position title
          <input v-model="positionTitle" maxlength="120" required />
        </label>
        <label>
          Student or employee ID
          <input v-model="studentOrEmployeeId" maxlength="100" required />
        </label>
        <label>
          Proof document link (HTTPS)
          <input v-model="proofDocumentUrl" type="url" maxlength="2048" placeholder="Link to your endorsement or officer ID" required />
        </label>
        <label>
          Why do you need organizer access?
          <textarea v-model="justification" rows="4" maxlength="4000" required />
        </label>
        <button type="submit" :disabled="submitting">
          {{ submitting ? "Submitting…" : "Submit application" }}
        </button>
      </form>
    </template>
  </section>
</template>
