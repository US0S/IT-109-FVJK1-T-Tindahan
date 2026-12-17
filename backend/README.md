# Spring Boot Backend

The backend follows Project Idea 4: Campus Event Booking & Ticketing.

## Database

PostgreSQL database:

`Campus_Event_Booking_&_Ticketing`

Configuration:

`src/main/resources/application.properties`

## Run

Configure the repository-root `.env` file like the reference project's local configuration. Replace the `replace-with-...` entries with your local values, or run the launcher and securely enter the database/seed passwords when prompted. A JWT secret is generated for the current launch when its value is still a placeholder. The `.env` file is gitignored and credentials are not committed.

```powershell
.\run-local.ps1
```

If PowerShell blocks the script, allow scripts for the current terminal only, then run it:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\run-local.ps1
```

The seed account usernames and emails are fixed; passwords are supplied at launch and are never stored in source. Demo seeding is opt-in with `$env:SEED_DEMO_DATA = 'true'`; leave it disabled in production. Launch `.\mvnw.cmd spring-boot:run` with `DB_PASSWORD` and `JWT_SECRET` set. Set `AUTH_COOKIE_SECURE=true` when serving over HTTPS; it remains `false` for local HTTP.

The launcher detects a healthy backend already listening on port `3002` and leaves it running. To intentionally restart it, first identify the listener and verify that it is the backend:

```powershell
Get-NetTCPConnection -LocalPort 3002 -State Listen
Get-Process -Id <OwningProcess>
Stop-Process -Id <OwningProcess>
.\run-local.ps1
```

### Local checkout and payment status

Run the app locally at `http://localhost:3000`. Xendit hosted checkout works in sandbox; local mode omits the hosted return URL, and the processing page checks payment status through the backend sync endpoint. Webhook delivery requires a deployed, publicly reachable backend; local demos can use payment synchronization instead.

## Compliance features

| Area | Implementation | Verification |
|---|---|---|
| Attendee event lockdown | Attendees receive `403` from event/tier mutation APIs; Nuxt routes `/organizer/**`, `/admin/**`, and `/events/create` redirect attendees to `/events`. | `POST /api/campus-events` as attendee -> `403` |
| XSS and security headers | Server-side plain-text escaping and global CSP, nosniff, frame, referrer, and permissions headers. | Inspect response headers and submit HTML text; markup is escaped |
| Rate limiting | Caffeine fixed-window filters on auth, checkout, and ticket verification routes; `429` includes `Retry-After`. | Repeat a protected request over configured limit |
| CAPTCHA | Server-side Google reCAPTCHA v2 verification when `CAPTCHA_ENABLED=true`; login, registration, and organizer applications require a valid token. | Use the official test keys only for demos; they always pass and display a red testing-only banner. Never use them in production. |
| Event/tier cache | Caffeine `published_events`, `published_event_detail`, and `tier_remaining_counts` cache regions with mutation eviction. | Start/restart events and observe cache eviction |
| Object storage | Supabase/S3-compatible adapter validates poster MIME and 5 MB limit and uses UUID object names. | `POST /api/uploads/poster` with valid/invalid files |
| QR ticket email | Async paid-ticket email with ZXing PNG CID QR and `qr_email_sent_at` idempotency. | Pay free/paid order; confirm one email and resend via `/api/ticket-orders/{id}/resend-ticket-email` |

API base:

`http://127.0.0.1:3002/api`

Flyway migrations are stored in `src/main/resources/db/migration`. New email/password registrations require configured SMTP email verification; Google sign-in requires `GOOGLE_CLIENT_ID`. Xendit checkout is optional and requires sandbox credentials and a configured callback token. See the repository-root [HOW_TO_RUN.md](../HOW_TO_RUN.md) for all environment variables and setup steps.

## Project Packages

- `model`: JPA entities and enums
- `repository`: Spring Data JPA repositories
- `security`: JWT and Spring Security configuration
- `controller`: REST API endpoints
- `dto`: authentication validation records
