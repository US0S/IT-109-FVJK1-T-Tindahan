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

The seed account usernames and emails are fixed; passwords are supplied at launch and are never stored in source. To disable demo seeding, set `$env:SEED_DEMO_DATA = 'false'` and launch `.\mvnw.cmd spring-boot:run` manually with `DB_PASSWORD` and `JWT_SECRET` set. Set `AUTH_COOKIE_SECURE=true` when serving over HTTPS; it remains `false` for local HTTP.

The launcher detects a healthy backend already listening on port `3002` and leaves it running. To intentionally restart it, first identify the listener and verify that it is the backend:

```powershell
Get-NetTCPConnection -LocalPort 3002 -State Listen
Get-Process -Id <OwningProcess>
Stop-Process -Id <OwningProcess>
.\run-local.ps1
```

API base:

`http://127.0.0.1:3002/api`

Flyway migrations are stored in `src/main/resources/db/migration`. New email/password registrations require configured SMTP email verification; Google sign-in requires `GOOGLE_CLIENT_ID`. Xendit checkout is optional and requires sandbox credentials and a configured callback token. See the repository-root [HOW_TO_RUN.md](../HOW_TO_RUN.md) for all environment variables and setup steps.

## Project Packages

- `model`: JPA entities and enums
- `repository`: Spring Data JPA repositories
- `security`: JWT and Spring Security configuration
- `controller`: REST API endpoints
- `dto`: authentication validation records
