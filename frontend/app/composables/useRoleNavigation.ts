import {
  Calendar,
  LayoutDashboard,
  ReceiptText,
  ScanLine,
  ShieldCheck,
  Ticket,
} from "@lucide/vue";
import type { Component } from "vue";
import type { UserRole } from "~/types/api";

export interface RoleNavigationItem {
  label: string;
  to: string;
  icon: Component;
}

const navigationByRole: Record<UserRole, RoleNavigationItem[]> = {
  ATTENDEE: [
    { label: "Overview", to: "/overview", icon: LayoutDashboard },
    { label: "Browse Events", to: "/events", icon: Calendar },
    { label: "My Tickets", to: "/tickets", icon: Ticket },
    { label: "Transactions", to: "/transactions", icon: ReceiptText },
  ],
  EVENT_ORGANIZER: [
    { label: "Dashboard", to: "/organizer", icon: LayoutDashboard },
    { label: "My Events", to: "/organizer/events", icon: Calendar },
    { label: "QR Scanner", to: "/organizer/scanner", icon: ScanLine },
    { label: "Sales Reports", to: "/organizer/reports", icon: ReceiptText },
  ],
  SUPER_ADMIN: [
    { label: "Admin Overview", to: "/admin", icon: LayoutDashboard },
    { label: "Event Approvals", to: "/admin/events", icon: ShieldCheck },
    { label: "Organizer Applications", to: "/admin/organizers", icon: ShieldCheck },
    { label: "Users & Roles", to: "/admin/users", icon: ShieldCheck },
  ],
};

const homeByRole: Record<UserRole, string> = {
  ATTENDEE: "/overview",
  EVENT_ORGANIZER: "/organizer",
  SUPER_ADMIN: "/admin",
};

export function roleHomeRoute(role: UserRole | null | undefined) {
  return role ? homeByRole[role] : "/login";
}

export function useRoleNavigation(role: MaybeRefOrGetter<UserRole | null | undefined>) {
  const currentRole = computed(() => toValue(role));

  const items = computed(() => {
    const value = currentRole.value;
    return value ? navigationByRole[value] : [];
  });

  const homeRoute = computed(() => {
    return roleHomeRoute(currentRole.value);
  });

  const roleLabel = computed(() => {
    switch (currentRole.value) {
      case "EVENT_ORGANIZER":
        return "Event Organizer";
      case "SUPER_ADMIN":
        return "Super Admin";
      default:
        return "Attendee";
    }
  });

  const searchPlaceholder = computed(() => {
    switch (currentRole.value) {
      case "EVENT_ORGANIZER":
        return "Search your events";
      case "SUPER_ADMIN":
        return "Search events, users, applications";
      default:
        return "Search campus events";
    }
  });

  const searchRoute = computed(() => {
    switch (currentRole.value) {
      case "EVENT_ORGANIZER":
        return "/organizer/events";
      case "SUPER_ADMIN":
        return "/admin/search";
      default:
        return "/events";
    }
  });

  return {
    items,
    homeRoute,
    roleLabel,
    searchPlaceholder,
    searchRoute,
    canCreateEvent: computed(() => currentRole.value === "EVENT_ORGANIZER"),
  };
}
