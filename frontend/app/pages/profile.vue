<script setup lang="ts">
import { apiMessage, useApi } from "~/composables/useApi";

definePageMeta({ middleware: "auth", breadcrumb: ["Account", "Profile"] });

interface PsgcArea {
  code: string;
  name: string;
}

interface ProfileData {
  id: string;
  username: string;
  email: string;
  emailVerified: boolean;
  hasLocalPassword: boolean;
  fullName: string | null;
  mobileNumber: string | null;
  regionCode: string | null;
  regionName: string | null;
  provinceCode: string | null;
  provinceName: string | null;
  cityCode: string | null;
  cityName: string | null;
  barangayCode: string | null;
  barangayName: string | null;
}

const api = useApi();
const auth = useAuth();
const currentUser = computed(() => auth.user.value);
const route = useRoute();
const router = useRouter();
const profile = ref<ProfileData | null>(null);
const regions = ref<PsgcArea[]>([]);
const provinces = ref<PsgcArea[]>([]);
const cities = ref<PsgcArea[]>([]);
const barangays = ref<PsgcArea[]>([]);
const googleIdToken = ref("");
const currentPassword = ref("");
const newEmail = ref("");
const newPassword = ref("");
const deletePassword = ref("");
const deletePhrase = ref("");
const error = ref("");
const notice = ref("");
const loading = ref(true);
const savingProfile = ref(false);
const changingEmail = ref(false);
const changingPassword = ref(false);
const deactivating = ref(false);
const showDeleteDialog = ref(false);
await auth.currentUser();
const googleEnabled = Boolean(useRuntimeConfig().public.googleClientId);
const deleteDialog = ref<HTMLDialogElement | null>(null);

async function loadAreas(path: string) {
  return api.request<PsgcArea[]>(path);
}

async function loadProfile() {
  error.value = "";
  loading.value = true;
  try {
    profile.value = await api.request<ProfileData>("/api/profile");
    regions.value = await loadAreas("/api/reference/psgc/regions");
    if (profile.value.regionCode) {
      provinces.value = await loadAreas(
        `/api/reference/psgc/regions/${encodeURIComponent(profile.value.regionCode)}/provinces`,
      );
    }
    if (profile.value.provinceCode) {
      cities.value = await loadAreas(
        `/api/reference/psgc/provinces/${encodeURIComponent(profile.value.provinceCode)}/cities-municipalities`,
      );
    } else if (profile.value.regionCode) {
      cities.value = await loadAreas(
        `/api/reference/psgc/regions/${encodeURIComponent(profile.value.regionCode)}/cities-municipalities`,
      );
    }
    if (profile.value.cityCode) {
      barangays.value = await loadAreas(
        `/api/reference/psgc/cities-municipalities/${encodeURIComponent(profile.value.cityCode)}/barangays`,
      );
    }
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load your profile and address reference data.");
  } finally {
    loading.value = false;
  }
}

await loadProfile();

function chooseArea(
  collection: PsgcArea[],
  code: string,
): PsgcArea | undefined {
  return collection.find((area) => area.code === code);
}

async function regionChanged() {
  if (!profile.value) return;
  const selected = chooseArea(regions.value, profile.value.regionCode ?? "");
  profile.value.regionName = selected?.name ?? null;
  profile.value.provinceCode = null;
  profile.value.provinceName = null;
  profile.value.cityCode = null;
  profile.value.cityName = null;
  profile.value.barangayCode = null;
  profile.value.barangayName = null;
  provinces.value = [];
  cities.value = [];
  barangays.value = [];
  if (selected) {
    try {
      provinces.value = await loadAreas(
        `/api/reference/psgc/regions/${encodeURIComponent(selected.code)}/provinces`,
      );
      if (!provinces.value.length) {
        cities.value = await loadAreas(
          `/api/reference/psgc/regions/${encodeURIComponent(selected.code)}/cities-municipalities`,
        );
      }
    } catch (caught) {
      error.value = apiMessage(caught, "Unable to load provinces for this region.");
    }
  }
}

async function provinceChanged() {
  if (!profile.value) return;
  const selected = chooseArea(provinces.value, profile.value.provinceCode ?? "");
  profile.value.provinceName = selected?.name ?? null;
  profile.value.cityCode = null;
  profile.value.cityName = null;
  profile.value.barangayCode = null;
  profile.value.barangayName = null;
  cities.value = [];
  barangays.value = [];
  if (selected) {
    try {
      cities.value = await loadAreas(
        `/api/reference/psgc/provinces/${encodeURIComponent(selected.code)}/cities-municipalities`,
      );
    } catch (caught) {
      error.value = apiMessage(caught, "Unable to load cities and municipalities.");
    }
  }
}

async function cityChanged() {
  if (!profile.value) return;
  const selected = chooseArea(cities.value, profile.value.cityCode ?? "");
  profile.value.cityName = selected?.name ?? null;
  profile.value.barangayCode = null;
  profile.value.barangayName = null;
  barangays.value = [];
  if (selected) {
    try {
      barangays.value = await loadAreas(
        `/api/reference/psgc/cities-municipalities/${encodeURIComponent(selected.code)}/barangays`,
      );
    } catch (caught) {
      error.value = apiMessage(caught, "Unable to load barangays.");
    }
  }
}

function barangayChanged() {
  if (!profile.value) return;
  profile.value.barangayName =
    chooseArea(barangays.value, profile.value.barangayCode ?? "")?.name ?? null;
}

async function saveProfile() {
  if (!profile.value) return;
  error.value = "";
  notice.value = "";
  savingProfile.value = true;
  try {
    profile.value = await api.request<ProfileData>("/api/profile", {
      method: "PATCH",
      body: {
        fullName: profile.value.fullName,
        mobileNumber: profile.value.mobileNumber,
        regionCode: profile.value.regionCode,
        regionName: profile.value.regionName,
        provinceCode: profile.value.provinceCode,
        provinceName: profile.value.provinceName,
        cityCode: profile.value.cityCode,
        cityName: profile.value.cityName,
        barangayCode: profile.value.barangayCode,
        barangayName: profile.value.barangayName,
      },
    });
    notice.value = "Profile details saved.";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to save profile details.");
  } finally {
    savingProfile.value = false;
  }
}

function reauthenticationBody() {
  return profile.value?.hasLocalPassword
    ? { currentPassword: currentPassword.value }
    : { googleIdToken: googleIdToken.value };
}

async function requestEmailChange() {
  error.value = "";
  notice.value = "";
  changingEmail.value = true;
  try {
    const response = await api.request<{ message: string }>("/api/profile/email-change", {
      method: "POST",
      body: {
        newEmail: newEmail.value.trim(),
        ...reauthenticationBody(),
      },
    });
    notice.value = response.message;
    newEmail.value = "";
    currentPassword.value = "";
    googleIdToken.value = "";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to request an email change.");
  } finally {
    changingEmail.value = false;
  }
}

async function confirmEmailChange(token: string) {
  try {
    const response = await api.request<{ message: string }>("/api/profile/email-change/confirm", {
      method: "POST",
      body: { token },
    });
    notice.value = response.message;
    auth.clearLocalSession();
    await router.replace("/login");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to confirm this email address.");
  }
}

onMounted(() => {
  const token = typeof route.query.emailToken === "string" ? route.query.emailToken : "";
  if (token) void confirmEmailChange(token);
});

async function updatePassword() {
  error.value = "";
  notice.value = "";
  changingPassword.value = true;
  try {
    const response = await api.request<{ message: string }>("/api/profile/password", {
      method: "POST",
      body: {
        newPassword: newPassword.value,
        ...reauthenticationBody(),
      },
    });
    notice.value = response.message;
    auth.clearLocalSession();
    await router.replace("/login");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to update your password.");
  } finally {
    changingPassword.value = false;
  }
}

async function deactivateAccount() {
  error.value = "";
  notice.value = "";
  deactivating.value = true;
  try {
    const response = await api.request<{ message: string }>("/api/profile", {
      method: "DELETE",
      body: {
        confirmation: deletePhrase.value,
        ...(profile.value?.hasLocalPassword
          ? { currentPassword: deletePassword.value }
          : { googleIdToken: googleIdToken.value }),
      },
    });
    notice.value = response.message;
    showDeleteDialog.value = false;
    auth.clearLocalSession();
    await router.replace("/login");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to deactivate this account.");
  } finally {
    deactivating.value = false;
  }
}

watch(showDeleteDialog, async (isOpen) => {
  await nextTick();
  if (isOpen && !deleteDialog.value?.open) deleteDialog.value?.showModal();
  else if (!isOpen && deleteDialog.value?.open) deleteDialog.value.close();
});
</script>

<template>
  <WorkspaceShell
    title="Profile & account"
    eyebrow="Personal settings"
    description="Manage your profile, Philippine address, sign-in details, and account status."
  >
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice notice-success" role="status">{{ notice }}</p>
    <p v-if="loading" class="loading-state">Loading your profile…</p>

    <OrganizerApplicationPanel v-if="currentUser?.role === 'ATTENDEE' && !loading" />

    <div v-if="profile && !loading" class="profile-settings">
      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Profile details</h2>
            <p>Your name, contact number, and address for event communications.</p>
          </div>
        </div>
        <form class="workspace-form profile-form" @submit.prevent="saveProfile">
          <label>
            Username
            <input :value="profile.username" readonly />
          </label>
          <label>
            Full name
            <input v-model="profile.fullName" maxlength="120" autocomplete="name" />
          </label>
          <label>
            Mobile number
            <input v-model="profile.mobileNumber" maxlength="30" autocomplete="tel" />
          </label>
          <h3 class="profile-section-title">PSGC address</h3>
          <label>
            Region
            <select v-model="profile.regionCode" @change="regionChanged">
              <option value="">Select a region</option>
              <option v-for="area in regions" :key="area.code" :value="area.code">{{ area.name }}</option>
            </select>
          </label>
          <label>
            Province
            <select v-model="profile.provinceCode" :disabled="!provinces.length" @change="provinceChanged">
              <option value="">Select a province</option>
              <option v-for="area in provinces" :key="area.code" :value="area.code">{{ area.name }}</option>
            </select>
          </label>
          <label>
            City / Municipality
            <select v-model="profile.cityCode" :disabled="!cities.length" @change="cityChanged">
              <option value="">Select a city or municipality</option>
              <option v-for="area in cities" :key="area.code" :value="area.code">{{ area.name }}</option>
            </select>
          </label>
          <label>
            Barangay
            <select v-model="profile.barangayCode" :disabled="!barangays.length" @change="barangayChanged">
              <option value="">Select a barangay</option>
              <option v-for="area in barangays" :key="area.code" :value="area.code">{{ area.name }}</option>
            </select>
          </label>
          <button type="submit" :disabled="savingProfile">
            {{ savingProfile ? "Saving…" : "Save profile" }}
          </button>
        </form>
      </section>

      <section v-if="!profile.hasLocalPassword" class="panel">
        <div class="panel-heading">
          <div>
            <h2>Confirm your Google account</h2>
            <p>Re-authenticate before changing security settings or deactivating this account.</p>
          </div>
        </div>
        <GoogleSignInButton
          v-if="googleEnabled"
          reauthenticate
          @credential="googleIdToken = $event"
        />
        <p v-else class="error" role="alert">Google sign-in is not configured; security changes are unavailable.</p>
        <p v-if="googleIdToken" class="notice notice-success" role="status">
          Google re-authentication complete.
        </p>
      </section>

      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Email address</h2>
            <p>
              {{ profile.email }}
              · {{ profile.emailVerified ? "Verified" : "Not verified" }}
            </p>
          </div>
        </div>
        <form class="workspace-form" @submit.prevent="requestEmailChange">
          <label>
            New email
            <input v-model="newEmail" type="email" autocomplete="email" maxlength="150" required />
          </label>
          <label v-if="profile.hasLocalPassword">
            Current password
            <input v-model="currentPassword" type="password" autocomplete="current-password" required />
          </label>
          <button
            type="submit"
            :disabled="changingEmail || !newEmail || (profile.hasLocalPassword ? !currentPassword : !googleEnabled || !googleIdToken)"
          >
            {{ changingEmail ? "Sending confirmation…" : "Send confirmation email" }}
          </button>
        </form>
      </section>

      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Password</h2>
            <p>
              {{ profile.hasLocalPassword ? "Confirm your current password before choosing a new one." : "Set a local password for this Google account." }}
            </p>
          </div>
        </div>
        <form class="workspace-form" @submit.prevent="updatePassword">
          <label v-if="profile.hasLocalPassword">
            Current password
            <input v-model="currentPassword" type="password" autocomplete="current-password" required />
          </label>
          <label>
            New password
            <input
              v-model="newPassword"
              type="password"
              autocomplete="new-password"
              minlength="8"
              maxlength="64"
              pattern="(?=.*[a-z])(?=.*[A-Z])(?=.*\d)[A-Za-z\d@$!%*?&#]{8,64}"
              required
            />
          </label>
          <button
            type="submit"
            :disabled="changingPassword || (profile.hasLocalPassword ? !currentPassword : !googleEnabled || !googleIdToken)"
          >
            {{ changingPassword ? "Updating…" : profile.hasLocalPassword ? "Change password" : "Set password" }}
          </button>
        </form>
      </section>

      <section class="panel profile-danger-zone">
        <div class="panel-heading">
          <div>
            <h2>Deactivate account</h2>
            <p>Sign-in will be disabled. Existing order and payment records are retained.</p>
          </div>
        </div>
        <button class="button button-danger" type="button" @click="showDeleteDialog = true">
          Deactivate my account
        </button>
      </section>
    </div>

    <dialog
      ref="deleteDialog"
      class="receipt-dialog"
      aria-labelledby="deactivate-title"
      @click.self="showDeleteDialog = false"
      @close="showDeleteDialog = false"
    >
      <div class="panel-heading">
        <div>
          <p class="workspace-eyebrow">This action cannot be undone</p>
          <h2 id="deactivate-title">Deactivate your account?</h2>
          <p>You will be signed out. Ticket and payment history will be retained for records.</p>
        </div>
      </div>
      <form class="workspace-form" @submit.prevent="deactivateAccount">
        <label>
          Type DELETE to confirm
          <input v-model="deletePhrase" autocomplete="off" required />
        </label>
        <label v-if="profile?.hasLocalPassword">
          Current password
          <input v-model="deletePassword" type="password" autocomplete="current-password" required />
        </label>
        <div class="receipt-actions">
          <button class="button button-secondary" type="button" @click="showDeleteDialog = false">Cancel</button>
          <button
            class="button button-danger"
            type="submit"
            :disabled="deactivating || deletePhrase !== 'DELETE' || (!profile?.hasLocalPassword && (!googleEnabled || !googleIdToken))"
          >
            {{ deactivating ? "Deactivating…" : "Confirm deactivation" }}
          </button>
        </div>
      </form>
    </dialog>
  </WorkspaceShell>
</template>
