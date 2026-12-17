<script setup lang="ts">
import { CalendarDays } from "@lucide/vue";
import type { CampusEvent, TicketTier } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["EVENT_ORGANIZER"],
  breadcrumb: ["Organizer", "My Events"],
});

const api = useApi();
const route = useRoute();
const router = useRouter();
const events = ref<CampusEvent[]>([]);
const searchText = ref(typeof route.query.q === "string" ? route.query.q : "");
const statusFilter = ref("ALL");
const showCreateForm = ref(route.query.create === "1");
const creatingEvent = ref(false);
const error = ref("");
const notice = ref("");
const saving = ref(false);
const cancellingEventId = ref<string | null>(null);
const editingEventId = ref<string | null>(null);
const tierFormEventId = ref<string | null>(null);
const editingTierId = ref<string | null>(null);
const savingTier = ref(false);
const deletingTierId = ref<string | null>(null);
const tierDraft = reactive({ name: "", price: "" as string | number, capacity: "" });
const draft = reactive({
  title: "",
  description: "",
  venue: "",
  category: "OTHER" as CampusEvent["category"],
  posterUrl: "",
  startAt: "",
  endAt: "",
});
const eventDraft = reactive({
  title: "",
  description: "",
  venue: "",
  category: "OTHER" as CampusEvent["category"],
  posterUrl: "",
  startAt: "",
  endAt: "",
});
interface TierDraft {
  name: string;
  price: string | number;
  capacity: string;
}
const newTier = (): TierDraft => ({ name: "", price: "", capacity: "" });
const tierDrafts = ref<TierDraft[]>([newTier()]);
const categoryOptions = [
  { value: "ACADEMIC", label: "Academic" },
  { value: "ARTS_CULTURE", label: "Arts & culture" },
  { value: "SPORTS_RECREATION", label: "Sports & recreation" },
  { value: "COMMUNITY", label: "Community" },
  { value: "LEADERSHIP", label: "Leadership" },
  { value: "OTHER", label: "Other" },
] as const;
const visibleEvents = computed(() => {
  const query = searchText.value.trim().toLocaleLowerCase();
  return events.value.filter((event) => {
    const matchesStatus = statusFilter.value === "ALL" || event.status === statusFilter.value;
    const matchesSearch = !query
      || [event.title, event.description, event.venue]
        .some((value) => value.toLocaleLowerCase().includes(query));
    return matchesStatus && matchesSearch;
  });
});

watch(() => route.query.q, (query) => {
  searchText.value = typeof query === "string" ? query : "";
}, { immediate: true });
watch(() => route.query.create, (create) => {
  showCreateForm.value = create === "1";
}, { immediate: true });

function addTierDraft() {
  tierDrafts.value.push(newTier());
}

function removeTierDraft(index: number) {
  if (tierDrafts.value.length > 1) tierDrafts.value.splice(index, 1);
}

function createPriceToCentavos(value: string | number) {
  const [whole, fraction = ""] = String(value).split(".");
  return Number(whole) * 100 + Number((fraction + "00").slice(0, 2));
}

async function createEvent() {
  error.value = "";
  notice.value = "";
  const pricePattern = /^\d{1,8}(?:\.\d{1,2})?$/;
  const tiersPayload = tierDrafts.value.map((tier) => ({
    name: tier.name.trim(),
    priceInCentavos: createPriceToCentavos(tier.price),
    capacity: Number(tier.capacity),
  }));
  if (!eventDraft.title.trim() || !eventDraft.description.trim() || !eventDraft.venue.trim()) {
    error.value = "Complete the event title, description, and venue.";
    return;
  }
  if (!eventDraft.startAt || !eventDraft.endAt
    || !Number.isFinite(Date.parse(eventDraft.startAt))
    || !Number.isFinite(Date.parse(eventDraft.endAt))
    || Date.parse(eventDraft.endAt) <= Date.parse(eventDraft.startAt)) {
    error.value = "Choose valid event dates and ensure the end is after the start.";
    return;
  }
  if (tierDrafts.value.some((tier) => {
    const priceInCentavos = createPriceToCentavos(tier.price);
    const capacity = Number(tier.capacity);
    return !tier.name.trim()
      || !pricePattern.test(String(tier.price))
      || !Number.isInteger(capacity)
      || capacity < 1
      || priceInCentavos > 2147483647;
  })) {
    error.value = "Enter a tier name, a price with up to two decimals, and a positive whole-number capacity.";
    return;
  }

  creatingEvent.value = true;
  try {
    await api.request<CampusEvent>("/api/campus-events", {
      method: "POST",
      body: {
        title: eventDraft.title.trim(),
        description: eventDraft.description.trim(),
        venue: eventDraft.venue.trim(),
        category: eventDraft.category,
        posterUrl: eventDraft.posterUrl.trim() || null,
        startAt: new Date(eventDraft.startAt).toISOString(),
        endAt: new Date(eventDraft.endAt).toISOString(),
        tiers: tiersPayload,
      },
    });
    notice.value = "Event submitted for review with its ticket tiers.";
    Object.assign(eventDraft, {
      title: "",
      description: "",
      venue: "",
      category: "OTHER",
      posterUrl: "",
      startAt: "",
      endAt: "",
    });
    tierDrafts.value = [newTier()];
    showCreateForm.value = false;
    const query = { ...route.query };
    delete query.create;
    await router.replace({ path: route.path, query });
    await loadEvents();
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to create the event.");
  } finally {
    creatingEvent.value = false;
  }
}

function startTierForm(event: CampusEvent, tier?: TicketTier) {
  tierFormEventId.value = event.id;
  editingTierId.value = tier?.id ?? null;
  Object.assign(tierDraft, {
    name: tier?.name ?? "",
    price: tier ? (tier.priceInCentavos / 100).toFixed(2) : "",
    capacity: tier ? String(tier.capacity) : "",
  });
  error.value = "";
  notice.value = "";
}

function cancelTierForm() {
  tierFormEventId.value = null;
  editingTierId.value = null;
}

function priceToCentavos(value: string) {
  if (!/^\d{1,8}(?:\.\d{1,2})?$/.test(value)) return null;
  const [whole, fraction = ""] = value.split(".");
  return Number(whole) * 100 + Number((fraction + "00").slice(0, 2));
}

async function saveTier(event: CampusEvent) {
  error.value = "";
  notice.value = "";
  const priceInCentavos = priceToCentavos(String(tierDraft.price).trim());
  const capacity = Number(tierDraft.capacity);
  const editingTier = event.tiers?.find((tier) => tier.id === editingTierId.value);
  if (!tierDraft.name.trim() || priceInCentavos === null
    || priceInCentavos > 2147483647
    || !Number.isInteger(capacity)
    || capacity < Math.max(1, editingTier?.soldCount ?? 1)) {
    error.value = "Enter a tier name, a valid price, and capacity of at least one and no less than tickets already reserved.";
    return;
  }

  savingTier.value = true;
  try {
    const saved = await api.request<TicketTier>(
      editingTierId.value
        ? `/api/ticket-tiers/${editingTierId.value}`
        : "/api/ticket-tiers",
      {
        method: editingTierId.value ? "PATCH" : "POST",
        body: {
          eventId: event.id,
          name: tierDraft.name.trim(),
          priceInCentavos,
          capacity,
        },
      },
    );
    const tiers = [...(event.tiers ?? [])];
    const index = tiers.findIndex((tier) => tier.id === saved.id);
    if (index >= 0) tiers.splice(index, 1, saved);
    else tiers.push(saved);
    event.tiers = tiers;
    notice.value = editingTierId.value ? "Ticket tier updated." : "Ticket tier added.";
    cancelTierForm();
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to save this ticket tier.");
  } finally {
    savingTier.value = false;
  }
}

async function deleteTier(event: CampusEvent, tier: TicketTier) {
  if (!window.confirm(`Remove the "${tier.name}" ticket tier?`)) return;
  error.value = "";
  notice.value = "";
  deletingTierId.value = tier.id;
  try {
    await api.request<void>(`/api/ticket-tiers/${tier.id}`, { method: "DELETE" });
    event.tiers = (event.tiers ?? []).filter((item) => item.id !== tier.id);
    if (editingTierId.value === tier.id) cancelTierForm();
    notice.value = "Ticket tier removed.";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to remove this ticket tier.");
  } finally {
    deletingTierId.value = null;
  }
}

function toLocalDateTime(value?: string | null) {
  if (!value) return "";
  const date = new Date(value);
  date.setMinutes(date.getMinutes() - date.getTimezoneOffset());
  return date.toISOString().slice(0, 16);
}

function editEvent(event: CampusEvent) {
  editingEventId.value = event.id;
  Object.assign(draft, {
    title: event.title,
    description: event.description,
    venue: event.venue,
    category: event.category ?? "OTHER",
    posterUrl: event.posterUrl ?? "",
    startAt: toLocalDateTime(event.startAt),
    endAt: toLocalDateTime(event.endAt),
  });
  error.value = "";
  notice.value = "";
}

function cancelEdit() {
  editingEventId.value = null;
}

async function saveEvent(event: CampusEvent) {
  error.value = "";
  notice.value = "";
  const startAt = Date.parse(draft.startAt);
  const endAt = Date.parse(draft.endAt);
  if (!Number.isFinite(startAt) || !Number.isFinite(endAt) || endAt <= startAt) {
    error.value = "Choose valid event dates and ensure the end is after the start.";
    return;
  }
  saving.value = true;
  try {
    const updated = await api.request<CampusEvent>(`/api/campus-events/${event.id}`, {
      method: "PATCH",
      body: {
        title: draft.title.trim(),
        description: draft.description.trim(),
        venue: draft.venue.trim(),
        category: draft.category,
        posterUrl: draft.posterUrl.trim() || null,
        startAt: new Date(draft.startAt).toISOString(),
        endAt: new Date(draft.endAt).toISOString(),
      },
    });
    events.value = events.value.map((item) => item.id === updated.id ? updated : item);
    editingEventId.value = null;
    notice.value = updated.status === "PENDING_APPROVAL"
      ? "Changes saved and submitted for approval."
      : "Event changes saved.";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to update this event.");
  } finally {
    saving.value = false;
  }
}

async function cancelEvent(event: CampusEvent) {
  if (!window.confirm(`Cancel "${event.title}"? This cannot be undone here.`)) return;
  error.value = "";
  notice.value = "";
  cancellingEventId.value = event.id;
  try {
    const updated = await api.request<CampusEvent>(`/api/campus-events/${event.id}/cancel`, {
      method: "POST",
    });
    events.value = events.value.map((item) => item.id === updated.id ? updated : item);
    notice.value = "Event cancelled.";
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to cancel this event.");
  } finally {
    cancellingEventId.value = null;
  }
}

async function loadEvents() {
  error.value = "";
  try {
  events.value = await api.request<CampusEvent[]>("/api/campus-events");
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to load your events.");
  }
}

await loadEvents();
</script>

<template>
  <WorkspaceShell
    title="My events"
    eyebrow="Organizer workspace"
    description="Manage events assigned to your organizer account and track their approval status."
  >
    <section v-if="showCreateForm" class="panel event-create-panel">
      <div class="panel-heading">
        <div>
          <h2>Create a campus event</h2>
          <p>New events are submitted for Super Admin approval.</p>
        </div>
      </div>
      <form class="workspace-form event-create-form" @submit.prevent="createEvent">
        <label>
          Event title
          <input v-model="eventDraft.title" maxlength="160" required />
        </label>
        <label>
          Description
          <textarea v-model="eventDraft.description" rows="3" maxlength="4000" required />
        </label>
        <label>
          Venue
          <input v-model="eventDraft.venue" maxlength="255" required />
        </label>
        <label>
          Category
          <select v-model="eventDraft.category">
            <option v-for="category in categoryOptions" :key="category.value" :value="category.value">
              {{ category.label }}
            </option>
          </select>
        </label>
        <label>
          Poster URL (optional)
          <input v-model="eventDraft.posterUrl" type="url" maxlength="255" />
        </label>
        <div class="event-date-grid">
          <label>
            Starts
            <input v-model="eventDraft.startAt" type="datetime-local" required />
          </label>
          <label>
            Ends
            <input v-model="eventDraft.endAt" type="datetime-local" required />
          </label>
        </div>
        <div class="tier-editor-heading">
          <div>
            <h3>Ticket tiers</h3>
            <p>Add one or more prices and capacities.</p>
          </div>
          <button class="button button-secondary" type="button" @click="addTierDraft">
            Add tier
          </button>
        </div>
        <div v-for="(tier, index) in tierDrafts" :key="index" class="tier-editor-row">
          <label>
            Tier name
            <input v-model="tier.name" maxlength="100" required />
          </label>
          <label>
            Price (PHP)
            <input v-model="tier.price" type="number" min="0" step="0.01" required />
          </label>
          <label>
            Capacity
            <input v-model="tier.capacity" type="number" min="1" step="1" required />
          </label>
          <button
            class="button button-secondary tier-remove-button"
            type="button"
            :disabled="tierDrafts.length === 1"
            :aria-label="`Remove tier ${index + 1}`"
            @click="removeTierDraft(index)"
          >
            Remove
          </button>
        </div>
        <button type="submit" :disabled="creatingEvent">
          {{ creatingEvent ? "Submitting…" : "Submit for approval" }}
        </button>
      </form>
    </section>
    <p v-if="notice" class="notice notice-success" role="status">{{ notice }}</p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <div v-if="events.length" class="event-filter-bar organizer-event-filters">
      <label class="event-search-filter">
        <span>Search your events</span>
        <input v-model="searchText" type="search" placeholder="Title, description, or venue" />
      </label>
      <label class="event-status-filter">
        <span>Event status</span>
        <select v-model="statusFilter" aria-label="Filter events by status">
          <option value="ALL">All statuses</option>
          <option value="PENDING_APPROVAL">Pending approval</option>
          <option value="PUBLISHED">Published</option>
          <option value="REJECTED">Rejected</option>
          <option value="CANCELLED">Cancelled</option>
        </select>
      </label>
      <p class="event-filter-count" aria-live="polite">
        Showing {{ visibleEvents.length }} of {{ events.length }} events
      </p>
    </div>
    <section v-if="visibleEvents.length" class="panel">
      <div class="event-list">
        <article v-for="event in visibleEvents" :key="event.id" class="event-list-row">
          <div class="event-list-main">
            <h3>{{ event.title }}</h3>
            <p>
              {{ event.venue }} ·
              {{ categoryOptions.find((category) => category.value === (event.category ?? "OTHER"))?.label ?? "Other" }} ·
              {{ event.tiers?.length ?? 0 }} ticket tiers
            </p>
            <p v-if="event.status === 'REJECTED' && event.rejectionReason" class="error">
              Review note: {{ event.rejectionReason }}
            </p>
          </div>
          <div class="event-list-row-actions">
            <span class="status-badge" :class="`status-${event.status.toLowerCase()}`">
              {{ event.status.replaceAll("_", " ") }}
            </span>
            <button
              v-if="event.status !== 'CANCELLED' && editingEventId !== event.id"
              class="button button-secondary"
              type="button"
              @click="editEvent(event)"
            >
              Edit
            </button>
            <button
              v-if="event.status !== 'CANCELLED'"
              class="button button-danger"
              type="button"
              :disabled="cancellingEventId === event.id"
              @click="cancelEvent(event)"
            >
              {{ cancellingEventId === event.id ? "Cancelling…" : "Cancel event" }}
            </button>
          </div>
          <form
            v-if="editingEventId === event.id"
            class="workspace-form event-edit-form"
            @submit.prevent="saveEvent(event)"
          >
            <label>
              Event title
              <input v-model="draft.title" maxlength="160" required />
            </label>
            <label>
              Description
              <textarea v-model="draft.description" rows="3" maxlength="4000" required />
            </label>
            <label>
              Venue
              <input v-model="draft.venue" maxlength="255" required />
            </label>
            <label>
              Category
              <select v-model="draft.category">
                <option v-for="category in categoryOptions" :key="category.value" :value="category.value">
                  {{ category.label }}
                </option>
              </select>
            </label>
            <label>
              Poster URL
              <input v-model="draft.posterUrl" type="url" maxlength="255" />
            </label>
            <div class="event-date-grid">
              <label>
                Starts
                <input v-model="draft.startAt" type="datetime-local" required />
              </label>
              <label>
                Ends
                <input v-model="draft.endAt" type="datetime-local" required />
              </label>
            </div>
            <div class="event-edit-actions">
              <button type="submit" :disabled="saving">
                {{ saving ? "Saving…" : "Save changes" }}
              </button>
              <button class="button button-secondary" type="button" @click="cancelEdit">
                Keep current details
              </button>
            </div>
          </form>

          <section class="managed-tier-section" :aria-label="`Ticket tiers for ${event.title}`">
            <div class="managed-tier-heading">
              <div>
                <h4>Ticket tiers</h4>
                <p>Update prices and capacity for this event.</p>
              </div>
              <button
                class="button button-secondary"
                type="button"
                @click="startTierForm(event)"
              >
                Add tier
              </button>
            </div>
            <p v-if="!event.tiers?.length" class="metric-note">No ticket tiers have been added.</p>
            <div v-else class="managed-tier-list">
              <article v-for="tier in event.tiers" :key="tier.id" class="managed-tier-row">
                <div>
                  <strong>{{ tier.name }}</strong>
                  <small>
                    {{ formatCentavos(tier.priceInCentavos) }}
                    · {{ tier.soldCount }} sold or reserved of {{ tier.capacity }}
                  </small>
                </div>
                <div class="managed-tier-actions">
                  <button
                    class="button button-secondary"
                    type="button"
                    @click="startTierForm(event, tier)"
                  >
                    Edit
                  </button>
                  <button
                    class="button button-danger"
                    type="button"
                    :disabled="deletingTierId === tier.id"
                    @click="deleteTier(event, tier)"
                  >
                    {{ deletingTierId === tier.id ? "Removing…" : "Remove" }}
                  </button>
                </div>
              </article>
            </div>
            <form
              v-if="tierFormEventId === event.id"
              class="workspace-form managed-tier-form"
              @submit.prevent="saveTier(event)"
            >
              <label>
                Tier name
                <input v-model="tierDraft.name" maxlength="100" required />
              </label>
              <label>
                Price (PHP)
                <input v-model="tierDraft.price" type="number" min="0" step="0.01" required />
              </label>
              <label>
                Capacity
                <input v-model="tierDraft.capacity" type="number" min="1" step="1" required />
              </label>
              <div class="managed-tier-form-actions">
                <button type="submit" :disabled="savingTier">
                  {{ savingTier ? "Saving…" : editingTierId ? "Save tier" : "Add tier" }}
                </button>
                <button
                  class="button button-secondary"
                  type="button"
                  @click="cancelTierForm"
                >
                  Cancel
                </button>
              </div>
            </form>
          </section>
        </article>
      </div>
    </section>
    <section v-else-if="!error && !events.length" class="empty-state">
      <div>
        <CalendarDays aria-hidden="true" />
        <h2>No events yet</h2>
        <p>New events you submit will appear here while they await approval.</p>
      </div>
    </section>
    <section v-else-if="!error" class="empty-state">
      <div>
        <CalendarDays aria-hidden="true" />
        <h2>No matching events</h2>
        <p>Try a different search or event status.</p>
      </div>
    </section>
  </WorkspaceShell>
</template>
