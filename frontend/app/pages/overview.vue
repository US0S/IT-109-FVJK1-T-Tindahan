<script setup lang="ts">
import { ArrowUpRight, CalendarDays, Ticket } from "@lucide/vue";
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

function formatDate(value?: string | null) {
  if (!value) return "Date to be announced";
  return new Date(value).toLocaleDateString("en-PH", {
    month: "short",
    day: "numeric",
    year: "numeric",
  });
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
            <p class="workspace-eyebrow">Campus life, in one place</p>
            <h2>Make room for something memorable.</h2>
            <p>Discover student events, reserve your spot, and keep your ticket ready for the door.</p>
            <NuxtLink class="button attendee-hero-button" to="/events">
              Explore campus events
              <ArrowUpRight aria-hidden="true" />
            </NuxtLink>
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
                class="attendee-featured-card"
                to="/events"
              >
                <div class="attendee-featured-poster">
                  <img v-if="event.posterUrl" :src="event.posterUrl" :alt="`Poster for ${event.title}`" />
                  <CalendarDays v-else aria-hidden="true" />
                </div>
                <div class="attendee-featured-copy">
                  <p class="attendee-event-date">{{ formatDate(event.startAt) }}</p>
                  <h3>{{ event.title }}</h3>
                  <p>{{ event.venue }}</p>
                  <strong v-if="event.tiers?.length">
                    From {{ formatCentavos(Math.min(...event.tiers.map((tier) => tier.priceInCentavos))) }}
                  </strong>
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
              <div class="attendee-ticket-qr">
                <ClientOnly>
                  <QrcodeVue :value="nextTicket.ticketUuid" :size="148" level="H" />
                </ClientOnly>
              </div>
              <h3>{{ nextTicket.tier.event.title }}</h3>
              <p>{{ nextTicket.quantity }} × {{ nextTicket.tier.name }}</p>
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
            <NuxtLink class="text-link" to="/profile">
              {{ application ? "View application" : "Apply to organize" }}
              <ArrowUpRight aria-hidden="true" />
            </NuxtLink>
          </section>
        </aside>
      </div>
    </div>
  </WorkspaceShell>
</template>
