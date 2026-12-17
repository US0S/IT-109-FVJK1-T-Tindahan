export type UserRole = "ATTENDEE" | "EVENT_ORGANIZER" | "SUPER_ADMIN";
export type OrganizationType = "USG" | "LCO" | "COLLEGE_COUNCIL" | "SPECIAL_INTEREST";
export type EventStatus = "PENDING_APPROVAL" | "PUBLISHED" | "REJECTED" | "CANCELLED";
export type EventCategory =
  | "ACADEMIC"
  | "ARTS_CULTURE"
  | "SPORTS_RECREATION"
  | "COMMUNITY"
  | "LEADERSHIP"
  | "OTHER";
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
  fullName?: string | null;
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
  category: EventCategory;
  organizer: Pick<User, "id" | "username" | "role">;
  posterUrl?: string | null;
  startAt?: string | null;
  endAt?: string | null;
  status: EventStatus;
  rejectionReason?: string | null;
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

export interface OrganizerSalesReport extends SalesReport {
  totalCapacity: number;
  reservedTickets: number;
  paidTickets: number;
  usedTickets: number;
  tiers: {
    tierId: string;
    name: string;
    priceInCentavos: number;
    capacity: number;
    reservedTickets: number;
    paidTickets: number;
    usedTickets: number;
    revenueInCentavos: number;
  }[];
  dailySales: {
    date: string;
    orders: number;
    tickets: number;
    revenueInCentavos: number;
  }[];
}

export interface SalesOrderRow {
  orderId: string;
  attendeeName: string;
  eventTitle: string;
  tierName: string;
  quantity: number;
  status: TicketStatus;
  paymentReference: string | null;
  unitPriceInCentavos: number;
  totalInCentavos: number;
  paidAt: string;
}

export interface PagedResponse<T> {
  items: T[];
  page: number;
  pageSize: number;
  totalItems: number;
  totalPages: number;
  hasPrevious: boolean;
  hasNext: boolean;
}

export type PasswordResetStatus = "PENDING" | "APPROVED" | "REJECTED" | "COMPLETED" | "EXPIRED";

export interface PasswordResetQueueItem {
  id: string;
  userId: string;
  username: string;
  email: string;
  fullName: string | null;
  role: UserRole;
  reason: string | null;
  status: PasswordResetStatus;
  reviewerUsername: string | null;
  reviewNotes: string | null;
  requestedAt: string;
  reviewedAt: string | null;
  tokenExpiresAt: string | null;
  completedAt: string | null;
}

export interface PasswordResetQueuePage {
  items: PasswordResetQueueItem[];
  page: number;
  pageSize: number;
  totalItems: number;
  totalPages: number;
  pendingCount: number;
  hasPrevious: boolean;
  hasNext: boolean;
}

export interface TicketVerificationResult {
  ticketUuid: string;
  attendeeName: string;
  eventTitle: string;
  tierName: string;
  status: TicketStatus;
  usedAt: string | null;
  verifiedBy: string | null;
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
