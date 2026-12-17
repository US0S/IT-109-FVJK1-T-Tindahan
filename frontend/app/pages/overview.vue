<script setup lang="ts">
import { ArrowUpRight, CalendarDays, MapPin, Ticket } from "@lucide/vue";
import QrcodeVue from "qrcode.vue";
import type { CampusEvent, OrganizationType, TicketOrder } from "~/types/api";
import { apiMessage, useApi } from "~/composables/useApi";
import { formatCentavos } from "~/utils/currency";

definePageMeta({
  middleware: ["auth", "role"],
  requiredRoles: ["ATTENDEE"],
  breadcrumb: ["Campus", "Overview"],
});

interface OrganizerApplicationSummary {
  id: string;
  organizationName: string;
  organizationType: OrganizationType;
  status: "PENDING" | "APPROVED" | "REJECTED";
  reviewNotes: string | null;
}

const auth = useAuth();
const api = useApi();
const user = computed(() => auth.user.value);
const events = ref<CampusEvent[]>([]);
const orders = ref<TicketOrder[]>([]);
const application = ref<OrganizerApplicationSummary | null>(null);
const error = ref("");
const loading = ref(true);
const ticketCopied = ref(false);

async function loadOverview() {
  error.value = "";
  const [eventResult, orderResult, applicationResult] = await Promise.allSettled([
    api.request<CampusEvent[]>("/api/campus-events/published"),
    api.request<TicketOrder[]>("/api/ticket-orders"),
    api.request<OrganizerApplicationSummary[]>("/api/organizer-applications/mine"),
  ]);
  const failures: string[] = [];

  if (eventResult.status === "fulfilled") {
    events.value = eventResult.value;
  } else {
    failures.push(`Events: ${apiMessage(eventResult.reason, "Unable to load events.")}`);
  }
  if (orderResult.status === "fulfilled") {
    orders.value = orderResult.value;
  } else {
    failures.push(`Ticket orders: ${apiMessage(orderResult.reason, "Unable to load tickets.")}`);
  }
  if (applicationResult.status === "fulfilled") {
    application.value = applicationResult.value[0] ?? null;
  } else {
    failures.push(`Organizer application: ${apiMessage(applicationResult.reason, "Unable to load your application.")}`);
  }
  error.value = failures.join(" ");
  loading.value = false;
}

await auth.currentUser();
await loadOverview();

const profileName = computed(() =>
  user.value?.fullName?.trim() || user.value?.username || "there",
);
const featuredEvents = computed(() => [...events.value]
  .filter((event) => !event.startAt || Date.parse(event.startAt) >= Date.now())
  .sort((left, right) => {
    const leftStart = left.startAt ? Date.parse(left.startAt) : Number.MAX_SAFE_INTEGER;
    const rightStart = right.startAt ? Date.parse(right.startAt) : Number.MAX_SAFE_INTEGER;
    return leftStart - rightStart;
  })
  .slice(0, 4));
const upcomingEventCount = computed(() =>
  events.value.filter((event) => !event.startAt || Date.parse(event.startAt) >= Date.now()).length,
);
const activeTicketCount = computed(() =>
  orders.value
    .filter((order) => order.status === "PAID")
    .reduce((total, order) => total + order.quantity, 0),
);
const nextTicket = computed(() => {
  const eventStart = (order: TicketOrder) => {
    const event = events.value.find((item) => item.id === order.tier.event.id);
    return event?.startAt ? Date.parse(event.startAt) : Number.MAX_SAFE_INTEGER;
  };
  const paidOrders = orders.value
    .filter((order) => order.status === "PAID")
    .sort((left, right) => eventStart(left) - eventStart(right));
  return paidOrders.find((order) => {
    const event = events.value.find((item) => item.id === order.tier.event.id);
    if (!event || event.status !== "PUBLISHED") return false;
    return !event.startAt || Date.parse(event.startAt) >= Date.now();
  }) ?? null;
});

function formatDateBadge(value?: string | null) {
  if (!value) return { month: "TBA", day: "—" };
  const date = new Date(value);
  return {
    month: date.toLocaleString("en-PH", { month: "short" }).toUpperCase(),
    day: date.toLocaleString("en-PH", { day: "2-digit" }),
  };
}

async function copyTicketCode() {
  if (!nextTicket.value) return;
  try {
    await navigator.clipboard.writeText(nextTicket.value.ticketUuid);
    ticketCopied.value = true;
  } catch (caught) {
    error.value = apiMessage(caught, "Unable to copy this ticket code.");
  }
}
</script>

<template>
  <WorkspaceShell
    title="Your campus"
    eyebrow="Attendee overview"
    :description="`Welcome, ${profileName}. Find events, keep your tickets close, and see what is next.`"
  >
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="loading-state">Loading your campus overview…</p>

    <div v-else class="workspace-stack">
      <div class="attendee-bento">
        <div class="attendee-bento-primary">
          <section class="attendee-hero">
            <div class="attendee-hero-copy">
              <p class="attendee-hero-eyebrow">Campus life, in one place</p>
              <h2>Make room for something memorable.</h2>
              <p>Discover student events, reserve your spot, and keep your ticket ready for the door.</p>
              <NuxtLink class="button attendee-hero-button" to="/events">
                Explore campus events
                <ArrowUpRight aria-hidden="true" />
              </NuxtLink>
            </div>
            <div class="attendee-hero-stats" aria-label="Your campus at a glance">
              <div>
                <strong>{{ upcomingEventCount }}</strong>
                <span>Upcoming events</span>
              </div>
              <div>
                <strong>{{ activeTicketCount }}</strong>
                <span>Active tickets</span>
              </div>
            </div>
          </section>

          <section class="panel attendee-featured-panel">
            <div class="panel-heading">
              <div>
                <h2>Coming up on campus</h2>
                <p>Published events you can book now.</p>
              </div>
              <NuxtLink class="text-link" to="/events">Browse all</NuxtLink>
            </div>
            <div v-if="featuredEvents.length" class="attendee-featured-grid">
              <NuxtLink
                v-for="event in featuredEvents"
                :key="event.id"
                class="attendee-event-row"
                to="/events"
              >
                <time class="attendee-date-tile" :datetime="event.startAt ?? undefined">
                  <strong>{{ formatDateBadge(event.startAt).day }}</strong>
                  <span>{{ formatDateBadge(event.startAt).month }}</span>
                </time>
                <div class="attendee-event-copy">
                  <h3>{{ event.title }}</h3>
                  <p><MapPin aria-hidden="true" />{{ event.venue }}</p>
                </div>
                <div class="attendee-event-link">
                  <strong v-if="event.tiers?.length">
                    From {{ formatCentavos(Math.min(...event.tiers.map((tier) => tier.priceInCentavos))) }}
                  </strong>
                  <ArrowUpRight aria-hidden="true" />
                </div>
              </NuxtLink>
            </div>
            <div v-else class="empty-state compact-empty-state">
              <div>
                <CalendarDays aria-hidden="true" />
                <h3>No upcoming events yet</h3>
                <p>New campus events will appear here as soon as they are published.</p>
              </div>
            </div>
          </section>
        </div>

        <aside class="attendee-bento-side">
          <section class="panel attendee-ticket-panel">
            <div class="panel-heading">
              <div>
                <h2>Your next ticket</h2>
                <p>Ready to scan at the entrance.</p>
              </div>
              <Ticket aria-hidden="true" />
            </div>
            <template v-if="nextTicket">
              <div class="attendee-ticket-pass">
                <div class="attendee-ticket-qr">
                  <ClientOnly>
                    <QrcodeVue :value="nextTicket.ticketUuid" :size="144" level="H" />
                  </ClientOnly>
                </div>
                <div class="attendee-ticket-copy">
                  <h3>{{ nextTicket.tier.event.title }}</h3>
                  <span class="attendee-ticket-tier">{{ nextTicket.quantity }} × {{ nextTicket.tier.name }}</span>
                  <button class="attendee-ticket-id" type="button" @click="copyTicketCode">
                    <code>{{ nextTicket.ticketUuid.slice(0, 8) }}…{{ nextTicket.ticketUuid.slice(-6) }}</code>
                    <span>{{ ticketCopied ? "Copied" : "Copy code" }}</span>
                  </button>
                </div>
              </div>
              <NuxtLink class="button button-secondary attendee-ticket-link" to="/tickets">
                View all tickets
              </NuxtLink>
            </template>
            <div v-else class="attendee-ticket-empty">
              <p>No paid tickets yet. Reserve a place at an upcoming event to see it here.</p>
              <NuxtLink class="text-link" to="/events">Find an event</NuxtLink>
            </div>
          </section>

          <section class="panel attendee-application-panel">
            <p class="workspace-eyebrow">Get involved</p>
            <h2>Organize an event</h2>
            <p v-if="application?.status === 'PENDING'">
              Your application for {{ application.organizationName }} is waiting for review.
            </p>
            <p v-else-if="application?.status === 'APPROVED'">
              Your organizer application is approved. Sign in again to activate your organizer workspace.
            </p>
            <p v-else-if="application?.status === 'REJECTED'">
              Your last application was declined. Review the feedback and update it from your profile.
            </p>
            <p v-else>
              Represent your student organization and request access to create campus events.
            </p>
            <NuxtLink class="attendee-application-link" to="/profile">
              {{ application ? "View application" : "Apply to organize" }}
              <span>↗</span>
            </NuxtLink>
          </section>
        </aside>
      </div>
    </div>
  </WorkspaceShell>
</template>
