# API & Service Communication Contracts

The application exposes 56 Spring REST endpoints through a Nuxt same-origin API proxy. Browser/API calls are synchronous HTTP; Xendit webhooks and external PSGC, Google identity, email, and PostgreSQL integrations are the principal cross-system flows.

## Service Catalog

| Service | Port | Category | Purpose |
|---|---:|---|---|
| Nuxt frontend (`frontend/`) | 3000 (development default) | API Layer | Renders attendee, organizer, and admin pages; proxies `/api/**` to the Spring API. |
| Campus Events API (`backend/`) | 3002 | API Layer / Business | Spring MVC controllers, authentication, event and ticket workflows, payment reconciliation, and integrations. |
| PostgreSQL | 5432 (local default) | Infrastructure | Relational system of record accessed by Spring Data JPA and Flyway. |
| Xendit | External HTTPS | External payment provider | Creates hosted invoices, supplies invoice status, and posts callbacks. |
| PSGC API | External HTTPS | External reference data | Supplies Philippine region, province, city/municipality, and barangay lists. |
| Google Identity | External HTTPS | External identity provider | Verifies Google ID tokens used by the backend sign-in flow. |
| SMTP provider | Configured host | External messaging | Sends email verification and account/organizer notifications. |

No separate API gateway, message broker, cache server, object-storage service, or independently deployed backend module was found in the repository configuration.

## API Endpoints Inventory

Routes below are grouped by controller. Unless noted, successful controller responses use Spring's default `200`; authorization and request errors are shaped by `ApiExceptionHandler`.

| Service / controller | Method and path | Request type | Response type |
|---|---|---|---|
| AuthController | `POST /api/auth/register` | `AuthDtos.RegisterRequest` | `Map<String,Object>` |
|  | `POST /api/auth/login` | `AuthDtos.LoginRequest` | `AuthDtos.AuthResponse` plus HttpOnly cookie |
|  | `POST /api/auth/google` | `AuthDtos.GoogleLoginRequest` | `AuthDtos.AuthResponse` plus HttpOnly cookie |
|  | `POST /api/auth/verify-email` | `AuthDtos.VerifyEmailRequest` | `Map<String,String>` |
|  | `POST /api/auth/resend-verification` | `AuthDtos.ResendVerificationRequest` | `Map<String,String>` |
|  | `POST /api/auth/logout` | No body; authenticated | `Map<String,Boolean>` plus cleared cookie |
|  | `GET /api/auth/me` | Authenticated principal | `Map<String,Object>` |
| MeController | `GET /api/me` | Authenticated principal | `Map<String,Object>` |
| ProfileController | `GET /api/profile` | Authenticated principal | `ProfileController.ProfileResponse` |
|  | `PATCH /api/profile` | `ProfileController.ProfileUpdate` | `ProfileController.ProfileResponse` |
|  | `POST /api/profile/email-change` | `ProfileController.EmailChange` | `Map<String,String>` |
|  | `POST /api/profile/email-change/confirm` | `ProfileController.EmailConfirmation` | `Map<String,String>` |
|  | `POST /api/profile/password` | `ProfileController.PasswordChange` | `Map<String,String>` plus cleared cookie |
|  | `DELETE /api/profile` | `ProfileController.DeactivateAccount` | `Map<String,String>` plus cleared cookie |
| PsgcReferenceController | `GET /api/reference/psgc/regions` | None | `List<PsgcReferenceController.Area>` |
|  | `GET /api/reference/psgc/regions/{code}/provinces` | Path `code` | `List<Area>` |
|  | `GET /api/reference/psgc/regions/{code}/cities-municipalities` | Path `code` | `List<Area>` |
|  | `GET /api/reference/psgc/provinces/{code}/cities-municipalities` | Path `code` | `List<Area>` |
|  | `GET /api/reference/psgc/cities-municipalities/{code}/barangays` | Path `code` | `List<Area>` |
| CampusEventController | `GET /api/campus-events/published` | None | `List<EventDtos.CampusEventResponse>` |
|  | `GET /api/campus-events` | Authenticated principal | `List<CampusEventResponse>` |
|  | `GET /api/campus-events/{id}` | Path `id`, principal | `CampusEventResponse` |
|  | `POST /api/campus-events` | `EventDtos.EventRequest` | `CampusEventResponse` |
|  | `PATCH /api/campus-events/{id}` | Path `id`, `EventRequest` | `CampusEventResponse` |
|  | `POST /api/campus-events/{id}/approve`, `/reject` | Path `id` | `CampusEventResponse` |
|  | `POST /api/campus-events/{id}/cancel` | Path `id`, principal | `CampusEventResponse` |
|  | `DELETE /api/campus-events/{id}` | Path `id` | Empty response |
|  | `GET /api/campus-events/reports/sales` | Principal | `List<Map<String,Object>>` |
|  | `GET /api/campus-events/reports/sales/details?eventId=` | Optional query `eventId`, principal | `List<OrganizerSalesReport>` |
| TicketTierController | `GET /api/ticket-tiers` | None | `List<EventDtos.TicketTierResponse>` |
|  | `POST /api/ticket-tiers` | `TicketTierController.TierRequest` | `TicketTierResponse` |
|  | `PATCH /api/ticket-tiers/{id}` | Path `id`, `TierRequest` | `TicketTierResponse` |
|  | `DELETE /api/ticket-tiers/{id}` | Path `id`, principal | Empty response |
| TicketOrderController | `GET /api/ticket-orders` | Principal | `List<TicketOrderResponse>` |
|  | `GET /api/ticket-orders/transactions?page=&status=&q=` | Query values, principal | `PagedResponse<TicketOrderResponse>` |
|  | `GET /api/ticket-orders/tickets?page=&status=&q=` | Query values, principal | `PagedResponse<TicketOrderResponse>` |
|  | `GET /api/ticket-orders/{id}/receipt` | Path `id`, principal | `ReceiptResponse` |
|  | `POST /api/ticket-orders` | `TicketOrderDtos.OrderRequest` | `TicketOrderResponse` |
|  | `POST /api/ticket-orders/verify` | `TicketOrderDtos.VerifyRequest` | `TicketOrderResponse` |
| TicketVerificationController | `POST /api/tickets/verify` | `TicketVerificationController.VerifyRequest` (`ticket_uuid`, optional `event_id`) | `TicketVerificationResponse` |
| PaymentController | `POST /api/payments/checkout` | `PaymentDtos.CheckoutRequest` | `PaymentDtos.PaymentResponse` |
|  | `GET /api/payments/{referenceId}` | Path `referenceId`, principal | `PaymentResponse` |
|  | `POST /api/payments/{referenceId}/sync` | Path `referenceId`, principal | `PaymentResponse` |
| XenditWebhookController | `POST /api/webhooks/xendit` | Callback-token header and provider JSON | `Map<String,Boolean>`; `202 Accepted` |
| OrganizerApplicationController | `GET /api/organizer-applications/mine` | Principal | `List<OrganizerApplicationDtos.ApplicationResponse>` |
|  | `POST /api/organizer-applications` | `OrganizerApplicationDtos.SubmitRequest` | `ApplicationResponse` |
|  | `GET /api/organizer-applications/pending` | Super Admin principal | `List<ApplicationResponse>` |
|  | `POST /api/organizer-applications/{id}/approve`, `/reject` | Path `id`, `OrganizerApplicationDtos.ReviewRequest` | `ApplicationResponse` |
| UserController | `GET /api/users` | Super Admin | `List<UserController.UserResponse>` |
|  | `GET /api/users/{id}` | Path `id`, Super Admin | `UserResponse` |
|  | `PATCH /api/users/{id}/role` | Path `id`, `UserController.RoleUpdateRequest` | `UserResponse` |
|  | `DELETE /api/users/{id}` | Path `id`, Super Admin | Empty response |
| SessionController | `GET /api/sessions` | Super Admin | `List<Session>` entity response |
|  | `DELETE /api/sessions/{id}` | Path `id`, Super Admin | Empty response |

There is no URL/header/query API versioning scheme. No file-upload, ticket-email, or `/api/profile/address` route is currently registered; address values are included in `PATCH /api/profile`.

## Management & Observability Endpoints

| Service | Endpoint | Custom metrics |
|---|---|---|
| Campus Events API | No configured Spring Boot Actuator endpoints found. | No custom Micrometer metrics found. |

The API error handler returns an `ApiError` response for mapped status, validation, malformed-body, access-denied, and data-integrity failures. An HTTP `401` from an unauthenticated `/actuator/health` request is not evidence that Actuator is installed; the dependency and endpoint configuration are absent.

## DTOs & Contracts

- Request/response DTOs are predominantly immutable Java records: `AuthDtos`, `EventDtos`, `PaymentDtos`, `TicketOrderDtos`, `OrganizerApplicationDtos`, `PagedResponse`, `ReceiptResponse`, `OrganizerSalesReport`, `TicketOrderResponse`, and `TicketVerificationResponse`.
- Controller-local immutable records cover profile operations, ticket-tier writes, scanner verification, and admin user/role responses.
- `PsgcReferenceController.Area` is the PSGC `{code,name}` contract. Enum values such as roles, event status, and ticket status serialize through Jackson.
- `CampusEventResponse` and report DTOs are API-facing projections. `User`, `TicketOrder`, and other JPA entities are service-level persistence models, not intended as general gateway DTOs.
- Exceptions: `/api/sessions` currently serializes `Session` entities directly; sales summary uses `Map<String,Object>`, and auth/me endpoints use generic maps. These contracts are less explicit and should be migrated to named response DTOs before versioning.
- Serialization is Spring MVC/Jackson JSON. No OpenAPI/Swagger, protobuf, GraphQL, or API version document was found.

## Communication Patterns

- **Browser to backend:** Nuxt proxies `/api/**` to `http://localhost:3002/api/**`; the browser uses the same-origin frontend URL. There is no separate API gateway or backend response-aggregation service.
- **Frontend composition:** The dashboard page issues event, ticket-order, and (for organizer/admin) sales requests concurrently and uses `Promise.allSettled` so one failed panel does not hide successful panels.
- **Backend internals:** Controllers call Spring service classes directly; services use Spring Data JPA repositories and PostgreSQL. There is no message broker or asynchronous application event infrastructure.
- **Xendit:** The payment service creates invoices with the legacy Invoice API and idempotency key, stores the provider reference, reconciles status through a server-to-server invoice lookup, and verifies callback tokens before processing webhooks. Browser return is not payment proof.
- **PSGC:** `PsgcReferenceController` calls the configured PSGC REST API synchronously and returns safe `502` errors when upstream requests fail.
- **Google and SMTP:** Google ID tokens are verified by `GoogleIdTokenVerifier`; account and organizer notifications use Spring `JavaMailSender`. Email sends are synchronous; a transactional email outbox is not currently present.
- **Retries and resilience:** No explicit HTTP connect/read timeout, retry policy, circuit breaker, bulkhead, or service discovery configuration was found. Provider failures are mapped to safe API errors; no automatic retry/fallback policy is configured.
- **Security:** Spring Security is stateless and uses an HttpOnly `campus_session` JWT cookie, BCrypt password encoding, role checks via `@PreAuthorize`, and a token-verified public Xendit webhook. CORS is restricted to local origins in the checked-in configuration. CSRF is disabled; the application itself does not configure TLS, so production TLS must terminate at its hosting proxy.
- **Current integration gaps relevant to the requested target:** Browser-side ticket QR rendering exists, but there is no QR email/outbox flow; event poster/proof upload endpoints and storage adapters are absent; event/tier response caching is absent; the PSGC cascade is implemented inline in the profile page rather than as `usePsgcAddress`; the landing route is `/dashboard`, not `/overview`. Google/local authentication and profile PSGC reads/writes already exist.

## Service Technology Matrix

| Service | Web | Data access | Discovery | Gateway | Actuator | Cache | Metrics |
|---|---|---|---|---|---|---|---|
| Nuxt frontend | Nuxt 4 / Vue 3 / Nitro | None | None | Same-origin `/api/**` proxy | None found | None found | None found |
| Campus Events API | Spring MVC (Boot 3.4.6) | Spring Data JPA / PostgreSQL | None | No; API service | None found | No product-data cache found; PSGC reference memoization only | None found |

## Service Communication Sequence

<!-- mermaid-checked: every participant uses `participant Id as "Label"`, no \n in aliases/messages/notes, every alt/opt/loop closed by end, no `:` inside any alias -->
```mermaid
sequenceDiagram
    participant Browser as "Browser"
    participant Nuxt as "Nuxt Frontend"
    participant API as "Spring REST API"
    participant Payment as "Payment Service"
    participant DB as "PostgreSQL"
    participant Xendit as "Xendit Invoice API"

    Browser->>Nuxt: POST /api/payments/checkout
    Nuxt->>API: Proxy checkout request
    API->>Payment: Validate attendee and selected orders
    Payment->>DB: Save pending payment and attach orders
    DB-->>Payment: Pending payment persisted
    Payment->>Xendit: POST /v2/invoices
    Xendit-->>Payment: Invoice ID and hosted invoice URL
    Payment->>DB: Save invoice ID and checkout URL
    Payment-->>API: PaymentResponse with checkout URL
    API-->>Nuxt: PaymentResponse
    Nuxt-->>Browser: Hosted checkout URL
    Browser->>Xendit: Navigate to hosted invoice
    Xendit-->>Browser: Redirect to payment processing URL
    Browser->>Nuxt: Load payment processing page
    Nuxt->>API: POST /api/payments/{referenceId}/sync
    API->>Payment: Synchronize invoice status
    Payment->>Xendit: GET /v2/invoices/{invoiceId}
    Xendit-->>Payment: Invoice status, amount, currency, reference
    Payment->>DB: Verify and apply idempotent terminal state
    DB-->>Payment: Updated payment and ticket state
    Payment-->>API: Verified PaymentResponse
    API-->>Nuxt: Verified payment status
    alt Payment status is PAID
        Nuxt-->>Browser: Navigate to success after verified status
    else Payment status is PENDING
        Nuxt-->>Browser: Show waiting status and continue checks
    else Payment status is EXPIRED or FAILED
        Nuxt-->>Browser: Show terminal failure and stop checks
    end
    Xendit-)API: POST /api/webhooks/xendit
    API->>Payment: Verify callback token and invoice identity
    Payment->>Xendit: Fetch invoice before applying callback
    Xendit-->>Payment: Authoritative invoice state
    Payment->>DB: Deduplicate event and persist state
```
