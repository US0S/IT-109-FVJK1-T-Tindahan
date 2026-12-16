# Campus Event Booking & Ticketing
## Technical Architecture, API Contract, and Implementation Blueprint

**Audience:** Full-stack engineering, USG/LCO event operators, Student Affairs administrators  
**Date:** 2026-12-16  
**Purpose:** Implementation-ready target specification for the existing Campus Events application.

## 0. Scope and Current-State Decisions

### Current repository baseline

- Frontend: Nuxt 4, TypeScript, Vue 3, Tailwind CSS; the workspace shell links "Overview" to `/overview`, while `/dashboard` redirects there for compatibility.
- Backend: Spring Boot 3.4.6 REST API. The Java runtime/compiler target is Java 25.
- Database: PostgreSQL with Flyway migrations. Do not describe the active database as MySQL or switch it without a separate approved data-migration plan.
- Payment: new Xendit checkouts use the legacy Invoice API (`POST /v2/invoices`) with success/failure redirects; existing Payment Sessions remain supported for status lookup. `/payment/processing` verifies state through the backend. Do not reintroduce a provider iframe.
- Identity: attendee, event organizer, and super-admin roles; Google ID-token sign-in and email/password authentication; an HttpOnly `campus_session` cookie.
- Address: PSGC backend proxy endpoints and profile address fields already exist; the profile page currently owns the cascading-select logic inline.
- Tickets: the frontend displays a QR generated from `ticketUuid`, but one order currently has one UUID even when its quantity is greater than one. There is no post-payment ticket email/outbox yet.
- Existing API routes include `/api/campus-events`, `/api/ticket-tiers`, `/api/ticket-orders`, `/api/payments`, `/api/webhooks/xendit`, `/api/reference/psgc`, and `/api/profile`.
- A base `/overview` route and dedicated nested admin/organizer workspaces are present. The requested Redis/Caffeine event cache, object-storage upload flow, ticket-email delivery, and reusable PSGC composable are not currently present. Email verification and organizer decision emails are plain-text SMTP messages.

### Target architecture choice

The requested target includes MySQL, Redis/Caffeine, object storage, and Xendit/PayMongo-compatible payment concepts. The repository currently runs on PostgreSQL and Xendit Invoice API. This blueprint defines **MySQL 8.4 LTS as a possible target data-store architecture**, while treating PostgreSQL-to-MySQL conversion as a separate, gated migration. Do not switch local or production data stores as a side effect of the integration work. First rehearse a Flyway-compatible schema/data migration, verify row counts and financial totals, and get explicit data-owner approval.

Use the existing Xendit Invoice integration as the active gateway. Keep provider-specific payloads and webhook handling behind an adapter; add another provider only when explicitly required and sandbox-tested. Never assume different providers have identical webhook payloads or status semantics.

### Explicit scope

- Support Attendee, Event Organizer, and Super Admin workflows.
- Sell standard ticket tiers only; no seat maps or individual seat selection.
- Enforce exactly 12 tickets per `/tickets` page and 15 transactions per `/transactions` page.
- Verify one individual ticket pass at a time through `POST /api/tickets/verify` with `ticket_uuid`.
- Use integer PHP centavos for all stored and transferred monetary amounts; do not use floating-point currency.
- Preserve `/dashboard` as a compatibility redirect and use `/overview` as the shell's top-level link.

## 1. System Architecture & Database Schema (MySQL + Caching + Storage)

### 1.1 Component topology

```text
Browser (Nuxt 4)
  | same-site JSON API, HttpOnly cookie, CSRF token
  v
Spring Boot API (Java 25)
  |-- MySQL 8.4 / Flyway (system of record)
  |-- Redis (production cache; optional) or Caffeine (single-node fallback)
  |-- S3-compatible object storage (event posters)
  |-- SMTP mail provider (verification, receipts, ticket delivery)
  |-- Google ID-token verification
  |-- PSGC address-provider adapter
  |-- Xendit adapter OR PayMongo adapter
        ^ hosted checkout is a top-level browser navigation
        | signed/token-verified callback + server-to-server status lookup
```

The browser never decides whether a payment is paid, whether a ticket is valid, or whether capacity remains. The API and relational database own those decisions. Cache data is disposable and must never be the authority for capacity, payments, ticket status, roles, or profile changes.

### 1.2 Data model

Use UUID identifiers (prefer `BINARY(16)` with a single consistent Hibernate UUID mapping; use UUID strings only at JSON boundaries). Store timestamps in UTC (`TIMESTAMP(6)`); present them in the user's locale. Keep a database migration for every schema change.

| Table | Important fields and constraints |
|---|---|
| `users` | `id`, normalized unique `username`, normalized unique nullable `email`, `password_hash` nullable only for Google-only accounts, `role`, `full_name`, `mobile_number`, PSGC region/province/city/barangay codes and display names, `active`, `email_verified`, `created_at`, `updated_at`, `deactivated_at`. |
| `auth_identities` | `id`, `user_id`, `provider` (`GOOGLE`), unique `(provider, provider_subject)`, verified provider email metadata. Do not store Google access tokens unless a separate integration requires them. |
| `sessions` | Revocable session/JWT identifier hash, `user_id`, `expires_at`, `revoked_at`, `created_at`. Revoke all active sessions on password/email security changes and account deactivation. |
| `campus_events` | `id`, organizer FK, title, description, venue, poster asset key, start/end UTC, `status`, audit timestamps. Index `(status, start_at)`, `(organizer_id, status)`. |
| `event_assets` | `id`, event FK, object key, original filename, MIME type, size, checksum, created by, created time. Store object keys, not arbitrary upload URLs. |
| `ticket_tiers` | `id`, event FK, name, `price_in_centavos BIGINT`, capacity, sold count, sale window, active flag. Lock the tier row when reserving inventory. |
| `ticket_orders` | `id`, attendee FK, tier FK, `quantity`, status, immutable event/tier/venue snapshot, `unit_price_in_centavos`, `total_in_centavos`, currency (`PHP`), payment reference, `paid_at`, `created_at`. The snapshot prevents later edits to a tier or event from rewriting a receipt. |
| `ticket_passes` | One row per admission pass: unique `ticket_uuid`, order FK, ordinal, `UNPAID/PAID/USED/CANCELLED`, `used_at`, `used_by`, created time. A quantity of three produces three independently verifiable QR passes. Migrate from the current single `ticket_orders.ticket_uuid` only after preserving existing pass IDs. |
| `payment_sessions` | `id`, unique public reference, `provider`, unique provider session ID, provider payment ID, checkout URL, expected amount in centavos, currency, `PENDING/PAID/EXPIRED/FAILED/CANCELLED/REFUND_REQUIRED`, user FK, expiry/paid timestamps, idempotency key, audit timestamps. Never store provider secrets here. |
| `payment_session_orders` | Unique `(payment_session_id, order_id)`; enforces the exact order set included in a multi-order checkout and supports safe retry/resume. |
| `payment_webhook_events` | Provider, unique provider event ID (or deterministic fallback key), event type, payload hash, received/processed timestamps, outcome. Do not rely on raw webhook arrival order. |
| `email_verification_tokens` | User FK, unique hashed token, expiry, consumed time, created time. Persist only a token hash. |
| `email_change_requests` | User FK, normalized pending email, unique hashed confirmation token, expiry, consumed time, created time. The existing email remains canonical until confirmation succeeds. |
| `outbox_events` | Transactional email/event work item, type, aggregate ID, payload, retry count, next attempt, processed time. This makes receipt and ticket email delivery reliable after payment commit. |
| `audit_events` | Actor, action, resource type/id, timestamp, request correlation ID, minimal redacted metadata. Never log passwords, tokens, full payment credentials, or QR payloads. |

**Relationship and inventory rules**

1. One attendee may have many orders. Each order references one tier and snapshots its price/title at purchase time.
2. One payment session may contain several unpaid orders. A provider callback applies only to the exact order set stored for that session.
3. Each quantity unit gets one `ticket_passes` row and one unique QR UUID. Do not reuse one order-level QR for multiple people.
4. Capacity is reserved in a database transaction: lock tier, check `capacity - sold_count`, increment sold count, create order and pass rows. Roll back all changes on failure.
5. On expiry/cancellation, release reserved capacity exactly once. Paid/used passes are never returned to inventory by a client-side action.
6. Preserve order and payment history when a user deactivates an account. Do not cascade-delete paid transactions, receipts, webhook records, or audit history.

### 1.3 Cache, PSGC, and object storage

- Enable Spring caching for published event summaries and per-event tier availability. Use Redis when `REDIS_URL` is configured; otherwise use Caffeine with a five-minute TTL and a maximum of 500 entries. A cache miss always reads the database/provider; cached inventory is never authoritative for a reservation.
- Evict published-event and tier-availability entries after the transaction commits for event create/update/approve/reject/cancel/delete, tier create/update/delete, order reservation/cancellation, and payment completion/expiry. Ticket-tier row locks remain the source of truth and prevent overselling.
- Do not use cache counters for ticket capacity or one-time QR scans; use row locks and database constraints.
- Provide one `StorageService` abstraction with a local-only development adapter and an S3-compatible MinIO/Supabase adapter; Cloudinary may be an optional adapter. `POST /api/files/upload` must require authentication and authorization, validate content server-side against `image/jpeg`, `image/png`, `image/webp`, and `application/pdf`, and reject files larger than 5 MiB (5,242,880 bytes). Generate object keys server-side; never fetch a user-supplied URL. Persist an asset ID/object key, not an arbitrary URL. Connect poster assets to owned events and proof assets to organizer applications.
- Keep PSGC upstream access behind the existing backend proxy and factor the frontend profile-page logic into a typed `composables/usePsgcAddress.ts`. Handle regions without provinces (including NCR) by requesting that region's cities/municipalities directly. Save PSGC codes and display names through the profile API; validate the parent-child hierarchy server-side.
- Configure Gmail-compatible SMTP through `smtp.gmail.com:587` with STARTTLS when credentials exist. Send ticket messages as HTML with CID-embedded QR images; never put ticket UUIDs into logs. Enqueue mail work in `outbox_events` in the same transaction that changes payment/ticket state. Local preview mode may render a sanitized message without sending it; delivery failure must not roll back a paid ticket.

Example environment keys (secrets remain in `.env`, never in source control):

```env
REDIS_URL=
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_SMTP_AUTH=true
MAIL_SMTP_STARTTLS=true
STORAGE_MODE=local
STORAGE_ENDPOINT=
STORAGE_BUCKET=campus-events
STORAGE_ACCESS_KEY=
STORAGE_SECRET_KEY=
STORAGE_PUBLIC_BASE_URL=
STORAGE_LOCAL_ROOT=./data/uploads
CLOUDINARY_URL=
GOOGLE_CLIENT_ID=
GOOGLE_CLIENT_SECRET=
NUXT_PUBLIC_GOOGLE_CLIENT_ID=
PSGC_API_BASE_URL=https://psgc.gitlab.io/api
MAIL_PREVIEW_ENABLED=true
```

In the current property-based backend, map these environment keys to Spring properties; keep local storage private and do not expose the filesystem root.

Equivalent Spring configuration keys:

```yaml
spring:
  mail:
    host: ${MAIL_HOST:smtp.gmail.com}
    port: ${MAIL_PORT:587}
    username: ${MAIL_USERNAME:}
    password: ${MAIL_PASSWORD:}
    properties:
      mail.smtp.auth: ${MAIL_SMTP_AUTH:true}
      mail.smtp.starttls.enable: ${MAIL_SMTP_STARTTLS:true}
app:
  cache:
    redis-url: ${REDIS_URL:}
    ttl: PT5M
    max-entries: 500
  mail:
    preview-enabled: ${MAIL_PREVIEW_ENABLED:true}
  storage:
    mode: ${STORAGE_MODE:local}
    endpoint: ${STORAGE_ENDPOINT:}
    bucket: ${STORAGE_BUCKET:campus-events}
    local-root: ${STORAGE_LOCAL_ROOT:./data/uploads}
  psgc:
    base-url: ${PSGC_API_BASE_URL:https://psgc.gitlab.io/api}
google:
  client-id: ${GOOGLE_CLIENT_ID:}
```

Implement cache-manager selection explicitly: nonblank `REDIS_URL` selects Redis; otherwise Caffeine is configured with the stated TTL and size bound. Do not configure a blank Redis URL as a valid Redis connection.

### 1.4 PostgreSQL-to-MySQL migration gate

The current Flyway history and schema are PostgreSQL-specific. For a requested MySQL deployment:

1. Inventory all PostgreSQL-specific types, indexes, defaults, constraints, queries, and Flyway migrations.
2. Write a new MySQL migration path (do not edit an already-applied Flyway migration). Convert UUID, timestamp-with-time-zone, text, boolean, and generated-ID handling explicitly.
3. Export and restore a scrubbed database copy; reconcile users, events, orders, individual passes, payment sessions, webhook keys, and centavo totals.
4. Run all repository/integration tests against MySQL (Testcontainers or a dedicated ephemeral MySQL instance), then exercise backup/restore and rollback.
5. Switch deployment configuration only after data-owner approval and a documented cutover/rollback window. Until then, PostgreSQL remains the current source of truth.

## 2. Backend API Specifications

### 2.1 Conventions and authorization

- Base path: `/api`; JSON fields use camelCase except the expressly required QR verification input `ticket_uuid`.
- Authenticated requests use the existing HttpOnly `campus_session` cookie and `credentials: include`. Cookie flags: `Secure` in production, `HttpOnly`, `SameSite=Lax`, `Path=/`.
- Because authentication is cookie-based, enable a CSRF defense for state-changing requests (synchronizer token or strict double-submit token plus Origin validation). Do not rely on CORS alone; do not leave CSRF disabled when exposing credentialed browser writes.
- Verify Google ID tokens server-side (issuer, audience, expiry, signature); never trust a client-supplied role or email verification flag.
- Enforce ownership and role checks in the service layer as well as controller annotations. The UI's hidden buttons are not authorization.
- Return consistent `application/problem+json` errors with `status`, stable `code`, safe `message`, optional field errors, and request ID. Use `401` unauthenticated, `403` unauthorized role/ownership, `404` unknown/private resource, `409` capacity/status/idempotency conflict, `422` invalid fields, `429` rate limit.
- List responses use server pagination:

```json
{
  "items": [],
  "page": 1,
  "pageSize": 15,
  "totalItems": 0,
  "totalPages": 0,
  "hasPrevious": false,
  "hasNext": false
}
```

`page` is 1-based for the API/UI. Page sizes are server constants: **12 for tickets**, **15 for transactions**. Ignore or reject client attempts to raise the limit. Sort by stable `(createdAt DESC, id DESC)` order. Clamp invalid page values to 1 or return `400`; never return an unbounded collection.

### 2.2 Roles and CRUD ownership

| Capability | Attendee | Event Organizer | Super Admin |
|---|---:|---:|---:|
| Browse published events and ticket tiers | Yes | Yes | Yes |
| Create/update own profile and security settings | Yes | Yes | Yes |
| Reserve/pay for tickets | Yes | No | No |
| Create/manage event and tiers | No | Own events | Any event |
| Approve/reject event; view university-wide reports | No | No | Yes |
| View own orders/receipts | Yes | N/A | As explicitly audited |
| View attendee/ticket data for managed events | No | Own events only | Yes, audited |
| Scan/verify pass | No | Own events only | Yes |

Six deliverable modules: identity/profile; events/approval; ticket tiers/inventory; orders/passes; payments/receipts; event operations (check-in and reports).

### 2.3 Auth and account APIs

Existing authentication routes should remain compatible:

| Method and route | Contract |
|---|---|
| `POST /api/auth/register` | `{username,email,password,role}`; only allowed self-registration roles; normalize and enforce unique email/username; initiate verification if enabled. |
| `POST /api/auth/login` | `{email,password}`; issue the existing HttpOnly cookie; rate-limit failures. |
| `POST /api/auth/google` | `{idToken}`; verify server-side, create/link identity safely, issue cookie. |
| `POST /api/auth/verify-email` | `{token}`; one-time, hashed, expiring token. |
| `POST /api/auth/resend-verification` | `{email}`; rate-limited and response must not disclose whether an account exists. |
| `POST /api/auth/logout` | Revoke current server-side session and clear cookie. |
| `GET /api/me` | Return only public identity/profile DTO, never password hash or internal auth data. |

New profile/security routes:

| Method and route | Contract |
|---|---|
| `GET /api/profile` | Current user's profile, editable fields, `hasLocalPassword`, and verification state. |
| `PATCH /api/profile` | Preserve the current profile contract. Address fields are `{regionCode,regionName,provinceCode,provinceName,cityCode,cityName,barangayCode,barangayName}`; validate the PSGC parent-child chain. |
| `PUT /api/profile/address` | Optional focused address contract for the cascading form; use the same code/name pairs and the same server-side hierarchy validation. Keep `PATCH /api/profile` as a compatibility path. |
| `POST /api/profile/email-change` | `{newEmail, currentPassword? , googleIdToken?}`; require recent re-authentication, reserve pending email, send confirmation to new address, notify old address. |
| `POST /api/profile/email-change/confirm` | `{token}`; atomically confirm uniqueness, replace email, mark verified, revoke sessions. |
| `POST /api/profile/password` | `{currentPassword?,newPassword}`; for a Google-only account, allow initial local password only after recent Google re-authentication; validate confirmation in UI, enforce password policy server-side, hash with the configured encoder, revoke other sessions. |
| `DELETE /api/profile` | `{confirmation:"DELETE",currentPassword? ,googleIdToken?}`; recent re-auth required. Deactivate account, revoke sessions, block future login, retain transaction/audit records, and queue policy-governed PII anonymization rather than cascading financial history. |

Use the existing authenticated backend proxy routes and preserve their exact base path:

- `GET /api/reference/psgc/regions`
- `GET /api/reference/psgc/regions/{code}/provinces`
- `GET /api/reference/psgc/regions/{code}/cities-municipalities` (province-less region fallback)
- `GET /api/reference/psgc/provinces/{code}/cities-municipalities`
- `GET /api/reference/psgc/cities-municipalities/{code}/barangays`

Return typed `{code,name}` records. Factor the current profile-page logic into `composables/usePsgcAddress.ts`; clear child values when a parent changes, memoize successful reads in the client, and handle NCR/HUC areas without a province.

### 2.4 Event and tier APIs

Current event routes are `/api/campus-events/published`, `/api/campus-events`, `/api/campus-events/{id}`, `/approve`, `/reject`, `/cancel`, and `/reports/sales`; tier routes are under `/api/ticket-tiers`. Preserve those routes while adding pagination, cache annotations, and stronger ownership checks.

| Method and route | Contract |
|---|---|
| `GET /api/campus-events/published?page=1&q=&from=&to=` | Public published-only grid data, paginated, with available tiers. |
| `GET /api/campus-events?page=1&status=` | Role-filtered admin/organizer workspace list; attendee sees published events only. |
| `POST /api/campus-events` | Organizer/admin creates an event with optional initial tiers; status defaults to `PENDING_APPROVAL`. Do not trust client-supplied organizer ID/status. |
| `GET /api/campus-events/{eventId}` | Event details after visibility/ownership check. |
| `PATCH /api/campus-events/{eventId}` | Organizer may edit own non-finalized event; admin may edit any. Tier price/capacity changes cannot rewrite sold-order snapshots or reduce capacity below sold/reserved quantity. |
| `POST /api/campus-events/{eventId}/approve` / `reject` | Super Admin only; log actor/time/reason; rejection requires a human-readable reason. |
| `DELETE /api/campus-events/{eventId}` | Prefer cancellation/soft-delete when orders exist; hard delete only when no dependent history exists. |
| `POST /api/ticket-tiers` / `PATCH /api/ticket-tiers/{id}` / `DELETE /api/ticket-tiers/{id}` | Organizer owns event or Super Admin; lock tier for capacity edits; never delete a tier with paid/pass history. |
| `GET /api/campus-events/reports/sales` | Organizer sees only own event totals; Super Admin sees university-wide totals. Aggregate captured payments using order snapshots, not current tier prices. |
| `GET /api/campus-events/reports/sales/details?eventId=&from=&to=` | Current detailed report; organizer scope is enforced server-side and date filters use the UTC paid date. Includes capacity, reserved/paid/used ticket counts, tier breakdown, and daily sales. |
| `GET /api/admin/reports/revenue?from=&to=` | Super Admin only; captured gross, refunds/refund-required, net, currency, and time range. Exclude pending/failed payments. |
| `POST /api/files/upload` | Multipart upload for an authorized event poster/banner or organizer proof document. Server validates MIME/size and stores a generated asset key through `StorageService`; response is an asset DTO, not a caller-controlled URL. |

Event status transitions: `PENDING_APPROVAL -> PUBLISHED | REJECTED`; only authorized admin may approve/reject. Published events may be cancelled; changes affecting already-purchased attendees require audit and notification. All event times are stored UTC and displayed in Asia/Manila.

### Current Admin and Organizer Route Mapping

The route parents are directory indexes (`pages/admin/index.vue` and `pages/organizer/index.vue`), not sibling `admin.vue`/`organizer.vue` layouts. This prevents a parent route from consuming child paths and leaves each workspace page directly addressable.

| UI route | Current behavior |
|---|---|
| `/admin` | Admin overview and publication queue. |
| `/admin/events` | Searchable event approval queue with status tabs, event details, and a required rejection note. |
| `/admin/organizers` | Organizer-application review queue, filterable by application status. |
| `/admin/users` | Search and role/status filters, client-side paging, role updates, and account activation controls. |
| `/organizer` | Organizer overview with event/order totals, paid revenue, and ticket verification. |
| `/organizer/events` | Search/filter, event editing, ticket-tier management, and review feedback. |
| `/organizer/scanner` | Ticket scanning plus recent persisted check-ins. |
| `/organizer/reports` | Sales/tier/capacity views, paid-date range filtering, check-in rate, and CSV export. |
| `/overview` | Shared role-aware overview; `/dashboard` redirects here. |

These pages use the repository's existing API routes rather than adding parallel `/api/admin/*` resources: event decisions use `POST /api/campus-events/{id}/approve|reject` (rejection body `{"reviewNotes":"..."}` and response `rejectionReason`); application review uses `GET /api/organizer-applications?status=`; admin creation and account changes use `POST /api/users/admins` and `PATCH /api/users/{id}/role|status`; and check-in history uses `GET /api/organizer/events/{eventId}/check-ins`. Admin creation is Super Admin-only and requires email verification before the new account can sign in. The check-in and report services enforce organizer ownership. User/event/application list filters and admin user pagination are currently applied in the frontend.

### 2.5 Order, ticket, transaction, and receipt APIs

| Method and route | Contract |
|---|---|
| `POST /api/ticket-orders` | `{tierId,quantity}` only. Ignore/reject client `status` and payment reference. Attendee-only; atomically reserve capacity and create a pending order/pass set. Free tiers may become paid immediately through a server-controlled path. |
| `GET /api/ticket-orders?page=1&status=&q=` | Transactions list. Search event title, order reference, payment reference, and tier; enforce **15 results max per page** on the server. Role-scoped; attendee sees own rows, organizer sees owned events only. |
| `GET /api/tickets?page=1&status=` | Pass cards, one item per admission QR; enforce **12 passes max per page**. Attendee sees own passes; organizers see scoped check-in data only. |
| `GET /api/ticket-orders/{orderId}/receipt` | Owner, scoped organizer, or audited admin; return immutable receipt DTO. Never reveal another attendee's email/profile to an unrelated organizer. |
| `POST /api/tickets/verify` | Organizer/admin; required body `{ "ticket_uuid": "..." }`. Verify one pass under a database row lock; transition `PAID -> USED` exactly once. Keep current `POST /api/ticket-orders/verify` as a compatibility alias. |
| `GET /api/tickets/{ticketId}/pass.png` or `/pass.pdf` | Owner only; generate/download the verified digital pass. Never expose a pass for an unpaid/cancelled order. |
| `POST /api/tickets/{ticketId}/resend-email` | Owner only; queue another delivery, rate-limited to one request per ticket per 60 seconds. Return `202 Accepted` when queued. |

Receipt response example:

```json
{
  "receiptNumber": "R-2026-8F12A3",
  "orderReference": "7ce5...uuid",
  "paymentReference": "xendit-or-paymongo-reference",
  "attendee": {"displayName": "Campus member", "email": "verified@example.edu"},
  "event": {"title": "Campus Arts Night", "venue": "University Theater"},
  "tier": {"name": "General Admission", "quantity": 2, "unitPriceInCentavos": 15000},
  "subtotalInCentavos": 30000,
  "feesInCentavos": 0,
  "totalPaidInCentavos": 30000,
  "currency": "PHP",
  "paymentMethod": "GCASH",
  "status": "PAID",
  "paidAt": "2026-12-16T08:10:00Z",
  "issuedAt": "2026-12-16T08:10:02Z"
}
```

Do not fabricate `paymentMethod` if the provider did not return it; use `null`/“Not reported”. A paid receipt is immutable except for an appended refund/adjustment record.

### 2.6 Payment gateway APIs and lifecycle

Retain the current API shape where possible:

- `POST /api/payments/checkout` with `{orderIds,contactName}`; attendee only; currently limited to 25 orders. Recalculate amount, ownership, price snapshots, and pending-payment conflicts on the server.
- `GET /api/payments/{referenceId}` returns session status and hosted URL only to its owning attendee.
- `POST /api/payments/{referenceId}/sync` performs a server-to-server provider lookup and returns the verified local state. Do not trust the browser return URL as proof of payment.
- `POST /api/webhooks/xendit` remains the active Xendit callback. Add a separate PayMongo callback route only when that adapter is enabled.
- Optional compatibility route `GET /api/orders/{id}/status` maps an owned order to its payment/order state; it must not replace the canonical payment-session API.

Backend adapter contract:

```text
PaymentGateway
  createCheckout(amount, currency, reference, lines, buyer, returnUrls, idempotencyKey)
    -> providerSessionId, checkoutUrl, expiresAt
  fetchCheckout(providerSessionId)
    -> normalizedStatus, amount, currency, paymentId, method, paidAt
  verifyWebhook(headers, body)
    -> verified provider event ID/type/session ID
```

Configure `PAYMENT_PROVIDER=xendit|paymongo` and provider-specific secrets outside source control. Xendit callback token and PayMongo webhook signature must be verified server-side. For each callback, validate signature/token, fetch the provider object from the provider API, compare provider session ID, currency, expected total, and terminal state, then apply a single idempotent transition. Record the unique event key before or in the same transaction as the state update.

State rules:

1. `PENDING -> PAID` only after a provider-verified successful capture and exact amount/currency match.
2. `PENDING -> EXPIRED | FAILED | CANCELLED` only from a verified provider status or explicit server expiry.
3. Repeated/out-of-order callbacks are idempotent. A duplicate paid event returns success without duplicating passes, receipt email, or revenue.
4. Amount/currency/session mismatch never marks an order paid; flag `REFUND_REQUIRED` and create an audited manual-review case.
5. A browser cancel/return is only a navigation signal. `/payment/processing` polls local status and calls server sync on a bounded schedule; webhook/provider polling is authoritative.
6. Do not create a second active checkout for orders already attached to a pending payment session. Resume the existing hosted URL or let the verified session expire before retrying.

### 2.7 QR verification and email delivery

- Add ZXing (`com.google.zxing`) to the backend and generate one high-contrast 300x300 PNG for every `ticket_passes.ticket_uuid`; do not encode attendee name, email, payment data, or other PII in the QR.
- On scan, authorize the organizer for that event (or Super Admin), load/lock the pass, require `PAID`, and atomically set `USED`, `used_at`, and `used_by`.
- An already-used pass returns `409 TICKET_ALREADY_USED` with a safe message; unpaid, cancelled, expired, unknown, and unauthorized passes do not change state.
- Publish one idempotent `TicketPaid` domain event after each successful `UNPAID -> PAID` transition, including verified provider sync/webhook and free-tier completion. A transactional outbox row is inserted in the same DB transaction; an async worker/listener sends only after commit.
- Send a mobile-friendly HTML message through Google SMTP with event title, venue, date/time, tier, order reference, attendee name, and CID-embedded QR passes. For orders with quantity > 1, attach/inline every unique pass and clearly label each ticket; retries must not create duplicate passes or duplicate outbox records.
- `POST /api/tickets/{ticketId}/resend-email` requeues delivery only for the authenticated owner and is limited to one request per ticket per 60 seconds. Provide PNG and PDF downloads from `/tickets`; download authorization is always checked server-side.
- Keep email delivery failures visible and retryable; payment completion is not rolled back because SMTP is temporarily unavailable.

## 3. Frontend UI/UX & Component Fixes

### Shared shell and accessibility

- Make the header identity badge a focusable link to `/profile` with an accessible label (“Profile and account settings”). Keep role label and sign-out action.
- Add `aria-current`, visible keyboard focus, semantic labels, loading/error/empty states, and `aria-live` announcements for payment and scan status.
- Use the existing Nuxt/Tailwind patterns and shared `WorkspaceShell`; reuse small typed components rather than duplicating filtering/pagination logic.
- Show Philippine peso consistently from integer centavos; show dates in `Asia/Manila`, retaining UTC values in API state.

### `/events`

- Replace the overly wide list with a responsive CSS grid: one column on narrow mobile, two columns at tablet/desktop, three only when available width supports readable cards.
- Use one stable poster frame (`aspect-video` / 16:9, `object-cover`) with a neutral fallback; avoid stretching uploaded images. Keep a compact date badge over the poster with sufficient contrast.
- Card hierarchy: poster/date, event title and status, venue and schedule, short description, tier price/availability selector, primary reserve action.
- Keep tier selectors compact and ensure sold-out/closed tiers are disabled with text (not color alone). Display availability from API, but the reservation transaction is authoritative.
- Fix confirmation banner link spacing and accessible separators: `View transaction | View ticket codes`; wrap naturally on mobile.
- Pending/rejected events are visible only to their organizer/admin; the public list remains published-only.

### `/tickets`: 12 passes per page

- Render individual pass cards from `/api/tickets`, not an unbounded order list. If the current order endpoint is used temporarily, expand quantity into pass cards only after the `ticket_passes` contract is implemented.
- Enforce exactly 12 items maximum from the API. Show “Showing X–Y of N”, `Previous`, numbered pages, and `Next`; disable boundary controls and keep keyboard navigation.
- Store `page` in the URL query. Reset to page 1 when status/search changes. After payment/scan, refresh the current page; if it becomes empty, navigate to the nearest valid page.
- Each pass card shows event/tier, one QR, pass status, order/receipt link, and event schedule. Hide attendee contact details from organizer views unless needed for check-in.

### `/transactions`: search, filters, 15 per page, receipt

- Remove the three summary metric cards (total transactions, awaiting payment, paid total).
- Put a labeled search input and status filters together above the list. Search event title, order reference, payment reference, or tier. Filters: All, Unpaid, Paid, Used, Cancelled.
- Debounce search (about 250 ms), cancel stale requests, and include `q`, `status`, and `page` in the URL query. Reset to page 1 when search/filter changes.
- Fetch server-paginated results only; the UI must never fetch all rows and slice locally. API caps each response to 15.
- Keep each row/card scannable: event/tier, quantity, order reference, payment reference, timestamp, total, status, and actions.
- Add `View receipt` for a paid order. Open an accessible dialog/page with all receipt fields, print CSS, “Print / Save as PDF” browser action, and a close action that returns focus to the trigger. Keep the server receipt endpoint as the source of truth.
- Use an explicit no-results message that preserves current search/filter values and offers “Clear filters”.

### `/checkout` and payment status

- Never place Xendit or PayMongo hosted checkout inside an iframe/webview. Provider CSP/X-Frame-Options is expected to block embedding.
- Keep the current direct `window.location.assign(checkoutUrl)` as the reliable fallback. If a separate popup experience is required, open a blank popup synchronously within the click handler before the API await; navigate it only after checkout creation succeeds. If blocked/closed, show an “Open full-page checkout” link and allow same-tab navigation.
- Validate that the returned URL is HTTPS and belongs to the configured provider host allowlist before navigation. Never construct the provider URL from client input.
- After returning, land at `/payment/processing?referenceId=...`; poll `GET /api/payments/{referenceId}` every 5 seconds with a bounded lifetime, call `/sync` periodically or on explicit user action, and stop on terminal state/unmount. Avoid a tight retry loop.
- The success page links to tickets and receipt. Failure/expiry gives a clear retry path only after the old payment session is confirmed terminal. `REFUND_REQUIRED` displays a support reference and disables duplicate checkout.
- Show amount, provider name, safe external checkout link, pending state, and accessible errors. Never display success based only on a provider redirect query parameter.

### `/profile`

- Add sections: Profile details; Address; Email and verification; Password; Account deactivation.
- Address fields cascade Region -> Province -> City/Municipality -> Barangay. Clear dependent selections when a parent changes. Keep both code and display label; show loading, no-data, and provider-unavailable states.
- Email update shows current verified address, pending new address, expiry/resend, and verification state. Do not switch the login email until confirmation.
- Password form has current password for local accounts; for Google-only accounts show “Set a password” and require recent Google re-authentication. Confirm new password in UI and enforce the same policy in backend.
- Deactivation dialog requires typing `DELETE` and re-authentication (password or recent Google auth). Explain loss of access and transaction-retention policy; confirm with a final non-destructive warning. On success clear client auth state and route to sign-in.
- Show success and field-level errors without silently discarding entered data.
- Move the current inline PSGC state/fetch logic into the typed `composables/usePsgcAddress.ts` composable and preserve province-less region/HUC behavior.

### `/overview`

- A base `pages/overview.vue` is present and `/dashboard` redirects to it. Complete the richer attendee-specific dashboard below without undoing that route compatibility.
- Use a responsive 12-column bento layout: personalized welcome/quick actions; the next upcoming paid pass with a show-QR dialog; three featured published events with availability indicators; address-completion and organizer-application status.
- Use the backend as the source for event/order/application data. Display capacity as advisory only; reservation remains locked and validated in the database.
- Keep role-aware actions: attendees get Browse Events/My Tickets/Apply; organizers and Student Affairs see their existing workspaces instead of attendee-only actions.

### Organizer upload flows

- Use a reusable `<FileUploadDropzone />` with drag/drop, keyboard selection, progress, size/type errors, cancellation, and image preview.
- Connect event poster/banner uploads in organizer create/edit and proof-document uploads in organizer applications to `POST /api/files/upload`. If no poster is uploaded, retain the existing collegiate fallback image.
- Do not persist browser temporary URLs. Save the returned server-generated asset ID/key after upload and validate ownership before attaching it to an event or application.

## 4. End-to-End Transaction & QR Verification Flow

1. **Discover:** Attendee loads published events, selects a tier and quantity. The page shows price and availability but does not reserve locally.
2. **Reserve:** `POST /api/ticket-orders` authenticates the attendee, locks the tier, confirms the event is published and on sale, verifies remaining capacity, snapshots price/event/tier details, increments reserved inventory, and returns order/pass references.
3. **Checkout:** Attendee selects one or more eligible unpaid orders. Server verifies ownership, no conflicting pending session, exact order set, total in centavos, and verified contact email; creates an idempotent provider session.
4. **Hosted payment:** Browser top-level navigates to the returned HTTPS checkout URL (or uses the optional click-opened popup). No iframe is created. The provider sends the user back to the processing route.
5. **Reconcile:** Provider webhook is signature/token checked and deduplicated. Backend independently fetches the provider session and checks amount/currency/reference. A matching capture atomically changes session/orders/passes to paid and inserts outbox messages. Client polling only reads/reconciles server state.
6. **Issue:** Receipt and one QR per pass are delivered by email and shown on `/tickets`. A pending/failed/expired order never displays a valid admission QR.
7. **Admit:** Organizer scans one QR. API confirms organizer/event scope, pass existence, paid state, and unused state under a row lock; updates exactly once to `USED`. Simultaneous/duplicate scans yield one success and subsequent `409 TICKET_ALREADY_USED`.
8. **Report:** Sales totals aggregate captured payments and immutable order snapshots. Pending, failed, and `REFUND_REQUIRED` are not counted as paid revenue. Refunds/adjustments are separate audited entries.

### Edge cases and expected behavior

| Case | Required behavior |
|---|---|
| Capacity consumed concurrently | Database row lock/constraint wins; losing request gets `409 SOLD_OUT`; no partial order/pass rows. |
| Same checkout request retried | Idempotency key returns the existing provider session; no duplicate charge/order. |
| Duplicate webhook | Unique event key and terminal transition make it a no-op; acknowledge safely. |
| Webhook before browser return | Backend marks paid; processing page reads paid state and navigates to success. |
| Browser return before webhook | Stay pending; bounded server sync checks provider; never mark paid from the return URL. |
| Provider unavailable | Keep `PENDING`, show retry/status message, preserve the existing hosted URL if still valid. |
| Wrong amount/currency/provider session | Do not issue passes; flag `REFUND_REQUIRED`, alert support/admin, preserve evidence. |
| Ticket scanned twice/concurrently | Exactly one `PAID -> USED`; all later requests receive already-used conflict. |
| Unpaid/cancelled/expired ticket scanned | Reject without changing state or revealing another attendee's data. |
| QR/email send failure after capture | Payment remains paid; outbox retries; user can still view QR in authenticated account. |
| Search/filter returns no data | Keep filter/search visible, offer clear action, no false error. |
| Account deactivated | Revoke sessions and prevent new authentication; preserve legally required finance/ticket records and audit trail. |

## 5. Implementation Sequence and Acceptance Gates

1. **Foundation:** Confirm database migration target (PostgreSQL retained vs MySQL cutover), add database-backed pagination DTOs and integration tests, add request IDs and CSRF validation for cookie-authenticated writes.
2. **Data/API:** Add order snapshots, pass-per-quantity model, indexes, receipt DTO, pagination/search, ownership guards, PSGC proxy, profile/email/password/deactivation workflows.
3. **Payments:** Extract the provider adapter from the current Xendit service, retain Xendit behavior, implement normalized status/idempotency contract, add PayMongo only as a separate tested adapter, verify webhook and amount reconciliation.
4. **Frontend:** Update `/events`, `/tickets`, `/transactions`, `/checkout`, header, and `/profile`; add accessible pagination/search/receipt states and remove summary cards/iframe use.
5. **Operations:** Add poster upload flow, SMTP outbox retries, Redis or Caffeine cache invalidation, and extend the existing organizer scanner and admin/event sales reports.
6. **Release:** Run unit, MySQL/PostgreSQL integration (for whichever database is active), security, provider sandbox, responsive/accessibility, and migration/backup-rehearsal gates. Deploy behind feature flags; monitor webhook lag, pending-session age, oversell conflicts, email retries, and duplicate scans.

### Acceptance checklist

- A payment transition queues an idempotent email only once after commit; the attendee receives an HTML email with a separate 300x300 PNG QR per pass, and an SMTP outage leaves delivery retryable without reverting payment.
- `/tickets` provides authorized PNG/PDF pass downloads and a resend action limited to one request per ticket per 60 seconds.
- `GET /api/campus-events/published` and per-event tier availability use bounded caches. Every event/tier/inventory/payment mutation invalidates the relevant entries only after the database transaction commits; concurrent reservation tests prove no overselling.
- `POST /api/files/upload` accepts only JPEG, PNG, WebP, or PDF content under or equal to 5 MiB; rejects spoofed MIME, oversized content, unauthorized upload types, and unsafe file names; returns a server-generated asset key.
- Event poster and organizer-application proof uploads persist object keys and enforce resource ownership. The reusable dropzone reports progress and validates previews.
- `usePsgcAddress.ts` handles region, province, city/municipality, and barangay selectors, including NCR and province-less HUC paths; both codes and names persist through the profile API.
- `/overview` has the requested welcome/actions, next paid pass/QR dialog, three featured events with advisory capacity, address completion, and organizer status; `/dashboard` remains a compatibility alias.
- Local email preview never logs secrets or QR payloads; local file storage is not publicly exposed. Production secrets are documented as environment variables only.
- `/transactions` has no three summary cards; search covers all four requested fields; filters work; API never returns more than 15 transaction rows.
- `/tickets` API and UI never return/render more than 12 individual passes per page, including orders with quantity greater than one.
- Receipt contains the specified references, attendee, event, tier, quantity, centavo totals, payment method when known, status, and timestamps; printing works without exposing another user's data.
- `/events` is a responsive 1/2/3-column grid with consistent 16:9 posters, visible date/venue/schedule/status, compact tiers, and correctly separated banner links.
- Checkout uses only hosted top-level navigation/popup, always has a full-page fallback, and never treats redirect as payment proof.
- Xendit callback is verified and reconciled; PayMongo is not enabled until its signature and sandbox tests pass.
- `/profile` can edit profile/PSGC address; email change requires confirmation; local-password change requires re-authentication; Google-only users can set an initial password after Google re-auth; deactivation requires explicit confirmation and preserves financial records.
- `POST /api/tickets/verify` accepts `{"ticket_uuid":"..."}` and performs one-time `PAID -> USED` verification with organizer scope.
- No 2D seating, client-authoritative payment status, unbounded pagination, or arbitrary server-side URL fetching is introduced.
- Tests cover authorization/ownership, quantity-to-pass mapping, concurrent capacity, 12/15 page caps, receipt snapshots, webhook replay/order, amount mismatch, email change expiry, Google-only password setup, account deactivation, and duplicate QR scans.

## 6. Developer Execution Prompt

Copy/paste prompt:

> Act as a Principal Full-Stack Engineer working in the existing Campus Events repository. Implement the remaining core integrations in this priority order: (1) ZXing ticket-pass generation and reliable Google SMTP email delivery, (2) Redis/Caffeine event and tier caching with after-commit invalidation, (3) validated object-storage uploads and reusable Nuxt dropzones, (4) typed PSGC address composable and NCR/HUC-safe profile cascade, and (5) the attendee `/overview` dashboard while preserving Google/local authentication.
>
> Before editing, inspect the repository and this blueprint. The actual stack is Nuxt 4/Vue 3, Spring Boot 3.4.6/Java 25, PostgreSQL/Flyway, Google ID-token validation, and Xendit Invoice API. Do not silently migrate PostgreSQL to MySQL or replace Xendit. Preserve existing route compatibility, profile data, payment reconciliation, ownership checks, and seeded roles. Do not duplicate existing Google sign-in or PSGC endpoints; extract/reuse them.
>
> Implement the data layer and transaction boundaries before UI work. A quantity of N must produce N independently verifiable passes, each with a unique ticket UUID. Publish an idempotent paid-ticket event once per successful `UNPAID -> PAID` transition, persist its email outbox record in the same transaction, and deliver asynchronously only after commit. SMTP failure must not roll back payment. Generate 300x300 QR PNGs with ZXing; email a responsive HTML ticket containing event, venue/time, tier, order reference, attendee, and CID images. Add owner-authorized PNG/PDF downloads and a resend endpoint rate-limited to once per ticket per 60 seconds.
>
> Cache only published event summaries and advisory tier availability. Use Redis only when `REDIS_URL` is configured; otherwise use bounded Caffeine (five-minute TTL, maximum 500 entries). Invalidate affected entries after the transaction commits for event, tier, reservation, payment, and cancellation changes. Capacity must remain database-authoritative and protected by row locks; prove this with concurrent reservation tests.
>
> Implement `StorageService` with local development and S3-compatible MinIO/Supabase adapters; Cloudinary is optional. Add authenticated `POST /api/files/upload`, server-side MIME/size validation (JPEG, PNG, WebP, PDF; maximum 5 MiB), server-generated object keys, and ownership checks. Wire uploads into event poster/banner editing and organizer proof submissions. Do not fetch arbitrary URLs or expose local storage paths.
>
> Extract `composables/usePsgcAddress.ts` from the existing profile page. Reuse `/api/reference/psgc/**`; support regions with no provinces (NCR/HUC) by fetching region cities directly. Persist both PSGC codes and display names through the profile API and validate parent-child relationships on the server.
>
> Add `/overview` with a responsive 12-column dashboard: personalized welcome and role-aware shortcuts, next upcoming paid pass with QR dialog, three featured published events with advisory capacity, address completion, and organizer application status. Keep `/dashboard` working as an alias. Keep Google and local authentication behavior intact.
>
> Add exact configuration keys to `.env.example` and the Spring configuration documentation, with safe local defaults and no committed secrets. Do not emit QR UUIDs, tokens, or provider secrets in logs. Add tests for payment transition replay, outbox deduplication/retry, quantity-to-pass mapping, cache invalidation after commit, capacity races, upload content/type/size/ownership checks, PSGC NCR/HUC selection, and overview data behavior. Run focused backend tests and the frontend typecheck/build. Report external credentials/services that could not be exercised; do not claim live-provider verification from mocked tests.
