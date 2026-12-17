# Campus Event Booking & Ticketing — How to Run

This guide starts the Java/Spring Boot API, PostgreSQL database, and Nuxt web app on Windows. The reference project is not needed at runtime.

## Prerequisites

- Java 25 or newer
- PostgreSQL 18 (or a compatible supported PostgreSQL release) and pgAdmin
- Node.js LTS and npm
- Git, if cloning the repository
- Optional: Google OAuth web client, SMTP account, and Xendit sandbox credentials for those integrations

## 1. Create the database

In pgAdmin, connect to your local PostgreSQL server and create this database:

```sql
CREATE DATABASE "Campus_Event_Booking_&_Ticketing";
```

Keep the exact capitalization and quote the database identifier. On a new empty database, Flyway creates the tables. On a database created by an earlier version, Flyway records a baseline and applies the current migrations; existing users are treated as verified so existing accounts continue to work.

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

- **Google:** Set `GOOGLE_CLIENT_ID` and `NUXT_PUBLIC_GOOGLE_CLIENT_ID` to the same Google OAuth Web client ID. For local development, add `http://127.0.0.1:3000`, `http://localhost:3000`, and, if Nuxt falls back to port 3001, the corresponding `:3001` origins to its authorized JavaScript origins. Google ID tokens are verified by the backend; no Google client secret is needed.
- **Email verification:** Configure `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, and `MAIL_FROM`, then set `EMAIL_VERIFICATION_ENABLED=true`. Standard account registration is disabled with an explicit service error until a sender is configured. Existing seeded accounts and verified Google accounts can still sign in.
- **Password recovery:** Uses the same SMTP settings and CAPTCHA configuration. Attendees submit a reset request from **Forgot password?**; a Super Admin reviews it in **Users & Roles → Password reset requests**. Approval sends a one-time link that expires after one hour. Set `RECOVERY_RATE_LIMIT_PER_MINUTE` to adjust the per-IP recovery limit (default: 5 requests/minute).
- **Xendit:** Set `XENDIT_SECRET_KEY` with `MONEY-IN-WRITE` permission and a private `XENDIT_CALLBACK_TOKEN`. Keep `XENDIT_API_URL=https://api.xendit.co`; new hosted checkouts use `POST /v2/invoices`, with the payer email and configurable `XENDIT_INVOICE_DESCRIPTION`. Enable the payment methods you want in the Xendit dashboard. Set `APP_FRONTEND_URL` to the frontend origin (`http://127.0.0.1:3000` locally, HTTPS in production). Local checkout returns to `/payment/processing`, which verifies status through the backend; it does not require a public tunnel. For deployed webhooks, configure the Xendit Invoice paid/expired callback to `/api/webhooks/xendit` and make its callback token match `XENDIT_CALLBACK_TOKEN`.
- **CAPTCHA:** `.env.example` contains Google's official reCAPTCHA v2 test keys for local/demo use, with both backend (`CAPTCHA_*`) and Nuxt (`NUXT_PUBLIC_CAPTCHA_*`) settings enabled. They automatically pass all verification and display a red **"for testing purposes only"** banner; they are not bot protection and must never be used in production. Replace both keys with real keys registered for your production domains. The public site key is safe to expose; never put the secret key in a `NUXT_PUBLIC_*` variable.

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

The web app is available at `http://127.0.0.1:3000` and proxies `/api/**` to the backend. Nuxt reads public CAPTCHA and Google client settings from the workspace-root `.env`; restart the frontend after changing them. The Google client ID and CAPTCHA site key are public values and must never be replaced with client or CAPTCHA secrets.

## 5. Demo accounts

Login uses email. The usernames are fixed; passwords are the values configured in `.env`:

| Role | Username | Email | Password variable |
| --- | --- | --- | --- |
| Super Admin | `super_admin`, `super_admin_2`, `super_admin_3` | `super.admin@campus.edu`, `super.admin2@campus.edu`, `super.admin3@campus.edu` | `SEED_SUPER_ADMIN_PASSWORD` |
| Event Organizer | `event_organizer`, `event_organizer_2`, `event_organizer_3` | `organizer@campus.edu`, `organizer2@campus.edu`, `organizer3@campus.edu` | `SEED_ORGANIZER_PASSWORD` |
| Attendee | `campus_attendee`, `campus_attendee_2`, `campus_attendee_3` | `attendee@campus.edu`, `attendee2@campus.edu`, `attendee3@campus.edu` | `SEED_ATTENDEE_PASSWORD` |

The nine seed accounts are marked verified; each role's three demo accounts share its configured local seed password. A newly registered email/password account must follow its email verification link before signing in. Google sign-in creates or links an attendee account only when Google reports the email as verified.

## 6. Smoke-test the workflows

1. Sign in as `campus_attendee`; open **My tickets** and **Transactions**. Both pages should show only orders belonging to that attendee, with tickets paginated at 12 and transactions at 15 per page.
2. As the attendee, browse published **Events**, reserve a ticket, and confirm the order appears in **My tickets** and **Transactions** as `UNPAID`. Attendees cannot create events or use organizer/admin pages.
3. Sign in as `event_organizer`, open **My Events**, create an event with one or more ticket tiers, and submit it. It should appear with `PENDING_APPROVAL` and be owned by that organizer.
4. Sign in as `super_admin`; approve the pending events. They should then be visible in the public published-event list.
5. Sign back in as an attendee; reserve a published ticket. Confirm it appears as `UNPAID` in Tickets/Transactions. Start Checkout and pay using an enabled Xendit sandbox method. Confirm Xendit returns to `/payment/processing` and the backend marks the order `PAID` only after a server-side invoice fetch verifies its reference, currency, and amount. Deployed callbacks must also pass the callback-token check.
6. Open the attendee’s paid ticket. Confirm the UUID is stable and that authorized event staff can verify it once; a second verification should be rejected as already used.
7. Test email registration using a mailbox handled by the configured SMTP service; follow the 24-hour verification link. For local Google sign-in, ensure the authorized origin and matching client ID are configured.
8. With CAPTCHA enabled, verify the checkbox on Login, Register, and Organizer Application. Submitting without a completed checkbox must show a clear message; after a failed password or API submission, the widget must reset and require a new token. The Google OAuth button must still work without solving the form CAPTCHA.
9. Repeat the frontend CAPTCHA checks on `http://localhost:3000`. Google's official test keys require no domain allowlist and should show the red testing-only banner.
10. Submit a password reset request from the login page, approve it as `super_admin`, follow the one-hour email link, and confirm the old session no longer works after the password changes.

The seeded demo passwords are local values that you choose. Do not copy passwords or keys into source files, screenshots, issue comments, or commits.

## Troubleshooting

- **Database connection refused:** Check that PostgreSQL is running, the database name is exact, and `DB_USERNAME`/`DB_PASSWORD` are correct.
- **Flyway validation/migration error:** Back up the database before manual changes. Existing schemas are baselined at version 1; review the migration error and database schema history before retrying.
- **`JWT_SECRET` error or all sessions expire after restart:** Set a stable secret at least 32 UTF-8 bytes long in `.env`. The local launcher may generate an ephemeral value if the file still contains a placeholder.
- **Registration reports email verification is not configured:** Configure SMTP and `MAIL_FROM`, then enable `EMAIL_VERIFICATION_ENABLED=true`.
- **Google sign-in is unavailable:** Verify that both client-ID variables match, that the Google OAuth client is a Web application, and that the browser origin is authorized.
- **Xendit checkout cannot start:** Check the sandbox secret, the centavo-to-PHP conversion, and the provider HTTP status shown in the error. Never log or share the secret key.
- **Xendit stays on its success page or returns to login:** Local mode omits Xendit return URLs. Reopen Tickets or Transactions to check status; the processing page can sync payment status with Xendit. For deployed use, set `APP_FRONTEND_URL` to the stable HTTPS frontend address.
- **Payment remains pending:** Check that the deployed callback URL is reachable over HTTPS, the callback token matches, and the Xendit session amount/reference match the local order. Use the processing page’s status check to perform a server-side session lookup.
- **Checkout says orders belong to a different session:** An order attached to an active Xendit checkout cannot be moved into a new checkout. Resume that payment from the Tickets or Checkout page, and select only other unpaid orders for a new checkout.
- **Port 3000/3002 is occupied:** Identify the process with `Get-NetTCPConnection` and `Get-Process -Id`; stop only the verified process if a restart is intended.
