export type UserRole = "ATTENDEE" | "EVENT_ORGANIZER" | "SUPER_ADMIN";
export type EventStatus = "PENDING_APPROVAL" | "PUBLISHED" | "REJECTED" | "CANCELLED";
export type TicketStatus = "UNPAID" | "PAID" | "USED" | "CANCELLED";
export type PaymentSessionStatus =
  | "PENDING"
  | "PAID"
  | "EXPIRED"
  | "FAILED"
  | "CANCELLED"
  | "REFUND_REQUIRED";

export interface User {
  id: string;
  username: string;
  email: string;
  role: UserRole;
}

export interface TicketTier {
  id: string;
  event?: EventSummary;
  name: string;
  priceInCentavos: number;
  capacity: number;
  soldCount: number;
}

export interface EventSummary {
  id: string;
  title: string;
  status: EventStatus;
}

export interface CampusEvent {
  id: string;
  title: string;
  description: string;
  venue: string;
  organizer: Pick<User, "id" | "username" | "role">;
  posterUrl?: string | null;
  startAt?: string | null;
  endAt?: string | null;
  status: EventStatus;
  tiers?: TicketTier[];
}

export interface TicketOrder {
  id: string;
  attendee: Pick<User, "id" | "username" | "role">;
  tier: TicketTier & { event: EventSummary };
  ticketUuid: string;
  quantity: number;
  status: TicketStatus;
  paymentReference: string | null;
  paidAt: string | null;
  usedAt: string | null;
  createdAt: string;
  pendingCheckout?: {
    referenceId: string;
    checkoutUrl: string;
  } | null;
}

export interface SalesReport {
  eventId: string;
  title: string;
  status: EventStatus;
  revenueInCentavos: number;
}

export interface AuthResponse {
  accessToken: string;
  user: User;
}

export interface PaymentSession {
  referenceId: string;
  status: PaymentSessionStatus;
  amountInCentavos: number;
  checkoutUrl: string | null;
  expiresAt: string | null;
}
