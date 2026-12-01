# Campus Event Booking & Ticketing — How to Run

This guide starts the Java/Spring Boot API, PostgreSQL database, and Nuxt web app on Windows. The reference project is not needed at runtime.

## Prerequisites

- Java 21 or newer
- PostgreSQL 18 (or a compatible supported PostgreSQL release) and pgAdmin
- Node.js LTS and npm
- Git, if cloning the repository
- Optional: Google OAuth web client, SMTP account, and Xendit sandbox credentials for those integrations

## 1. Create the database

In pgAdmin, connect to your local PostgreSQL server and create this database:

```sql
CREATE DATABASE "Campus_Event_Booking_&_Ticketing";
```

Keep the exact capitalization and quote the database identifier. On a new empty database, Flyway creates the tables. On a database created by an earlier version, Flyway records a baseline and applies the new verification/payment migration; existing users are treated as verified so existing accounts continue to work.

## 2. Configure environment variables

Copy `.env.example` to `.env` at the repository root and replace each `replace-with-...` placeholder. `.env` is ignored by Git; do not commit real credentials.

Required for the backend:

| Variable | Purpose |
| --- | --- |
| `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL account |
| `JWT_SECRET` | At least 32 UTF-8 bytes; keep it stable between restarts |
| `SEED_SUPER_ADMIN_PASSWORD` | Local `super_admin` demo password |
| `SEED_ORGANIZER_PASSWORD` | Local `event_organizer` demo password |
| `SEED_ATTENDEE_PASSWORD` | Local `campus_attendee` demo password |

All three seed passwords must follow the login policy: 8–64 characters, at least one uppercase letter, one lowercase letter, and one digit; only letters, digits, and `@$!%*?&#` are allowed. The seed values are applied when each demo user is first created. Changing a value in `.env` does not change an existing user's password, so reset an existing demo account through your local database/admin procedure if its password must change.

Optional integrations:

- **Google:** Set `GOOGLE_CLIENT_ID` and `NUXT_PUBLIC_GOOGLE_CLIENT_ID` to the same Google OAuth Web client ID. Add every exact browser origin you use to its authorized JavaScript origins, including the current HTTPS frontend tunnel origin (for example `https://<frontend-tunnel-host>`; enter only the origin, without a path). For local development, add `http://127.0.0.1:3000`, `http://localhost:3000`, and, if Nuxt falls back to port 3001, the corresponding `:3001` origins. A new Cloudflare Quick Tunnel hostname must also be added. Google ID tokens are verified by the backend; no Google client secret is needed.
- **Email verification:** Configure `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, and `MAIL_FROM`, then set `EMAIL_VERIFICATION_ENABLED=true`. Standard account registration is disabled with an explicit service error until a sender is configured. Existing seeded accounts and verified Google accounts can still sign in.
- **Xendit:** Set `XENDIT_SECRET_KEY` and a private `XENDIT_CALLBACK_TOKEN` from your Xendit sandbox/dashboard. Keep `XENDIT_API_URL=https://api.xendit.co`. Ticket prices are stored in centavos locally and converted to PHP units for Xendit. For local callbacks and return URLs, expose the backend and frontend through HTTPS tunnels, set `APP_FRONTEND_URL` to the HTTPS frontend URL, and register `https://<backend-tunnel>/api/webhooks/xendit` as the Xendit payment-session callback URL. The callback token in the Xendit dashboard must match `XENDIT_CALLBACK_TOKEN`.

For production, use a real HTTPS frontend URL, set `AUTH_COOKIE_SECURE=true`, and supply secrets through the deployment platform’s secret manager rather than a local file.

## 3. Start the backend

The recommended launcher reads the root `.env`, prompts securely for any missing database/demo passwords, and starts the backend:

```powershell
cd backend
.\run-local.ps1
```

To run Maven directly instead, set the required variables in that PowerShell process first:

```powershell
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "<your-local-postgres-password>"
$env:JWT_SECRET = "<at-least-32-random-bytes>"
$env:SEED_SUPER_ADMIN_PASSWORD = "<local-super-admin-password>"
$env:SEED_ORGANIZER_PASSWORD = "<local-organizer-password>"
$env:SEED_ATTENDEE_PASSWORD = "<local-attendee-password>"
.\mvnw.cmd spring-boot:run
```

The API is available at `http://127.0.0.1:3002/api`. The first run applies database migrations and seeds demo users/events when `SEED_DEMO_DATA=true`.

If PowerShell reports that port 3002 is already in use, inspect the listener before stopping anything:

```powershell
Get-NetTCPConnection -LocalPort 3002 -State Listen
Get-Process -Id <OwningProcess>
```

The `backend/run-local.ps1` launcher reuses a healthy process. To deliberately restart an old backend after updating code, stop only the verified listener PID, then start `.\run-local.ps1` from `backend`.

## 4. Start the frontend

In a second PowerShell window:

```powershell
cd frontend
npm install
npm run dev
```

The web app is available at `http://127.0.0.1:3000` and proxies `/api/**` to the backend. Nuxt reads `NUXT_PUBLIC_GOOGLE_CLIENT_ID` from the workspace-root `.env`; restart the frontend after changing it. The Google client ID is public and must never be replaced with a client secret.

## 5. Demo accounts

Login uses email. The usernames are fixed; passwords are the values configured in `.env`:

| Role | Username | Email | Password variable |
| --- | --- | --- | --- |
| Super Admin | `super_admin` | `super.admin@campus.edu` | `SEED_SUPER_ADMIN_PASSWORD` |
| Event Organizer | `event_organizer` | `organizer@campus.edu` | `SEED_ORGANIZER_PASSWORD` |
| Attendee | `campus_attendee` | `attendee@campus.edu` | `SEED_ATTENDEE_PASSWORD` |

The seed accounts are marked verified. A newly registered email/password account must follow its email verification link before signing in. Google sign-in creates or links an attendee account only when Google reports the email as verified.

## 6. Smoke-test the workflows

1. Sign in as `campus_attendee`; open **Tickets** and **Transactions**. Both pages should show only orders belonging to that attendee and return without a permission error.
2. As the attendee, open **Events**, create an event with one or more ticket tiers, and submit it. It should appear with `PENDING_APPROVAL`.
3. Sign in as `event_organizer` and repeat event creation. Its event and ticket tiers should be owned by that organizer.
4. Sign in as `super_admin`; approve the pending events. They should then be visible in the public published-event list.
5. Sign back in as an attendee; reserve a published ticket. Confirm it appears as `UNPAID` in Tickets/Transactions. Start Checkout, pay using Xendit sandbox methods, and verify the backend marks the order `PAID` only after a callback-token-verified webhook and a server-side session fetch agree on reference and amount.
6. Open the attendee’s paid ticket. Confirm the UUID is stable and that authorized event staff can verify it once; a second verification should be rejected as already used.
7. Test email registration using a mailbox handled by the configured SMTP service; follow the 24-hour verification link. For local Google sign-in, ensure the authorized origin and matching client ID are configured.

The seeded demo passwords are local values that you choose. Do not copy passwords or keys into source files, screenshots, issue comments, or commits.

## Troubleshooting

- **Database connection refused:** Check that PostgreSQL is running, the database name is exact, and `DB_USERNAME`/`DB_PASSWORD` are correct.
- **Flyway validation/migration error:** Back up the database before manual changes. Existing schemas are baselined at version 1; review the migration error and database schema history before retrying.
- **`JWT_SECRET` error or all sessions expire after restart:** Set a stable secret at least 32 UTF-8 bytes long in `.env`. The local launcher may generate an ephemeral value if the file still contains a placeholder.
- **Registration reports email verification is not configured:** Configure SMTP and `MAIL_FROM`, then enable `EMAIL_VERIFICATION_ENABLED=true`.
- **Google sign-in is unavailable:** Verify that both client-ID variables match, that the Google OAuth client is a Web application, and that the browser origin is authorized.
- **Xendit checkout cannot start:** Check the sandbox secret, the centavo-to-PHP conversion, and the provider HTTP status shown in the error. Never log or share the secret key.
- **Xendit stays on its success page or returns to login:** The backend omits return URLs unless `APP_FRONTEND_URL` is HTTPS. Use an HTTPS tunnel for the frontend, set `APP_FRONTEND_URL` to that tunnel URL, and open the app through that same URL before signing in and checking out; browser session cookies are scoped to the hostname. If login is required after returning from Xendit, signing in resumes the original payment-status page. Set the Xendit webhook URL to the HTTPS backend tunnel plus `/api/webhooks/xendit`, restart the backend, then create a new checkout; existing sessions keep their original return settings.
- **Payment remains pending:** Check that the public callback URL is reachable over HTTPS, the callback token matches, and the Xendit session amount/reference match the local order. Use the processing page’s status check to perform a server-side session lookup.
- **Checkout says orders belong to a different session:** An order attached to an active Xendit checkout cannot be moved into a new checkout. Resume that payment from the Tickets or Checkout page, and select only other unpaid orders for a new checkout.
- **Port 3000/3002 is occupied:** Identify the process with `Get-NetTCPConnection` and `Get-Process -Id`; stop only the verified process if a restart is intended.
