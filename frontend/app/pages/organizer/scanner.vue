<script setup lang="ts">
import { Camera, Check, CircleX, ScanLine } from "@lucide/vue";
import type { CampusEvent, TicketVerificationResult } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["EVENT_ORGANIZER"],
  breadcrumb: ["Organizer", "QR Scanner"],
});

interface CheckIn {
  order: TicketVerificationResult;
  scannedAt: string;
}

const api = useApi();
const events = ref<CampusEvent[]>([]);
const selectedEventId = ref("");
const ticketUuid = ref("");
const checkIns = ref<CheckIn[]>([]);
const error = ref("");
const loading = ref(true);
const verifying = ref(false);
const feedback = ref<{ success: boolean; message: string; order?: TicketVerificationResult } | null>(null);
const queuedTicketUuids: string[] = [];
let verifyingTicketUuid = "";

try {
  events.value = await api.request<CampusEvent[]>("/api/campus-events");
  const publishedEvents = events.value.filter((event) => event.status === "PUBLISHED");
  events.value = publishedEvents;
  selectedEventId.value = publishedEvents[0]?.id ?? "";
  if (selectedEventId.value) await loadCheckIns();
} catch (caught) {
  error.value = apiMessage(caught, "Unable to load your published events.");
} finally {
  loading.value = false;
}

async function loadCheckIns() {
  if (!selectedEventId.value) {
    checkIns.value = [];
    return;
  }
  try {
    const results = await api.request<TicketVerificationResult[]>(
      `/api/organizer/events/${selectedEventId.value}/check-ins`,
    );
    checkIns.value = results.map((order) => ({
      order,
      scannedAt: order.usedAt ?? new Date().toISOString(),
    }));
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load recent check-ins.");
  }
}

watch(selectedEventId, () => {
  void loadCheckIns();
});

async function verifyTicket(value: string) {
  const uuid = value.trim();
  if (!uuid || !selectedEventId.value) return;
  if (verifying.value) {
    if (uuid !== verifyingTicketUuid && !queuedTicketUuids.includes(uuid)) {
      queuedTicketUuids.push(uuid);
    }
    return;
  }
  verifyingTicketUuid = uuid;
  verifying.value = true;
  feedback.value = null;
  try {
    const order = await api.request<TicketVerificationResult>("/api/tickets/verify", {
      method: "POST",
      body: { ticket_uuid: uuid, event_id: selectedEventId.value },
    });
    feedback.value = {
      success: true,
      message: "Verified — entry allowed.",
      order,
    };
    checkIns.value = [{ order, scannedAt: order.usedAt ?? new Date().toISOString() }, ...checkIns.value].slice(0, 20);
    ticketUuid.value = "";
  } catch (caught) {
    feedback.value = {
      success: false,
      message: apiMessage(caught, "Ticket verification failed. Entry denied."),
    };
  } finally {
    verifying.value = false;
    verifyingTicketUuid = "";
    const nextTicketUuid = queuedTicketUuids.shift();
    if (nextTicketUuid) void verifyTicket(nextTicketUuid);
  }
}

function submitManualTicket() {
  void verifyTicket(ticketUuid.value);
}
</script>

<template>
  <WorkspaceShell
    title="QR ticket scanner"
    eyebrow="Organizer check-in"
    description="Scan or enter a ticket code to verify entry for one of your published events."
  >
    <template #actions>
      <NuxtLink class="button button-secondary" to="/organizer">
        <Camera aria-hidden="true" />
        Organizer tools
      </NuxtLink>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="loading-state">Loading your published events…</p>
    <section v-else-if="!events.length" class="empty-state">
      <div>
        <ScanLine aria-hidden="true" />
        <h2>No published events</h2>
        <p>Ticket scanning becomes available after one of your events is published.</p>
      </div>
    </section>
    <div v-else class="workspace-stack">
      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Active event</h2>
            <p>Tickets are checked against the selected event and your organizer account.</p>
          </div>
        </div>
        <label class="scanner-camera-select">
          Select event
          <select v-model="selectedEventId">
            <option v-for="event in events" :key="event.id" :value="event.id">
              {{ event.title }}
            </option>
          </select>
        </label>
      </section>

      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Scan a ticket</h2>
            <p>Allow camera access, upload a QR image, or enter the ticket UUID manually.</p>
          </div>
          <ScanLine aria-hidden="true" />
        </div>
        <ClientOnly>
          <TicketQrScanner
            @decoded="verifyTicket"
            @error="(message) => { feedback = { success: false, message }; }"
          />
          <template #fallback>
            <p class="loading-state">Preparing camera scanner…</p>
          </template>
        </ClientOnly>
        <form class="workspace-form scanner-manual-form" @submit.prevent="submitManualTicket">
          <label for="ticket-uuid">Manual ticket UUID</label>
          <input
            id="ticket-uuid"
            v-model="ticketUuid"
            autocomplete="off"
            placeholder="Paste or scan a ticket code"
            required
          />
          <button type="submit" :disabled="verifying || !selectedEventId">
            <ScanLine aria-hidden="true" />
            {{ verifying ? "Checking…" : "Verify ticket" }}
          </button>
        </form>
        <div
          v-if="feedback"
          class="notice"
          :class="{ 'notice-success': feedback.success, 'scanner-denied': !feedback.success }"
          :role="feedback.success ? 'status' : 'alert'"
        >
          <component :is="feedback.success ? Check : CircleX" aria-hidden="true" />
          <div>
            <strong>{{ feedback.success ? "Verified — Entry Allowed" : "Entry denied" }}</strong>
            <p>{{ feedback.message }}</p>
            <template v-if="feedback.order">
              <p>
                {{ feedback.order.attendeeName }} ·
                {{ feedback.order.eventTitle }} ·
                {{ feedback.order.tierName }}
              </p>
              <small>
                Ticket {{ feedback.order.ticketUuid }} ·
                Used {{ feedback.order.usedAt ? new Date(feedback.order.usedAt).toLocaleString() : "just now" }}
              </small>
            </template>
          </div>
        </div>
      </section>

      <section class="panel">
        <div class="panel-heading">
          <div>
            <h2>Recent check-ins</h2>
            <p>Latest successful scans recorded for this event.</p>
          </div>
        </div>
        <div v-if="checkIns.length" class="sales-list">
          <article v-for="checkIn in checkIns" :key="checkIn.order.ticketUuid" class="sales-row">
            <div>
              <strong>{{ checkIn.order.attendeeName }} · {{ checkIn.order.tierName }}</strong>
              <small>{{ checkIn.order.ticketUuid }}</small>
            </div>
            <time :datetime="checkIn.scannedAt">
              {{ new Date(checkIn.scannedAt).toLocaleTimeString() }}
            </time>
          </article>
        </div>
        <p v-else class="metric-note">No successful check-ins during this session.</p>
      </section>
    </div>
  </WorkspaceShell>
</template>
