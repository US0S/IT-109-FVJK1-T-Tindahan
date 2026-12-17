# Campus Event Booking & Ticketing

Full-stack implementation of Project Idea 4.

For setup, database migrations, optional Google/email/Xendit configuration, and smoke tests, see [HOW_TO_RUN.md](./HOW_TO_RUN.md).

## Technology Stack

| Layer         | Technology                                        |
| ------------- | ------------------------------------------------- |
| Frontend      | Nuxt 3, TypeScript, Tailwind CSS                  |
| Backend       | Spring Boot (Java)                                |
| Database      | pgAdmin                                           |
| Security      | Spring Security, JWT HttpOnly cookie, BCrypt      |
| UI components | Shadcn-Vue-compatible Vue components and Tailwind |

## Structure

```text
frontend/  Nuxt 3 frontend
backend/   Spring Boot REST API
```

## Roles

- Attendee: browse published events, create events for review, and purchase/view tickets.
- Event Organizer: create events, manage ticket tiers/capacity, and verify tickets.
- Super Admin: approve/reject events and view sales reports.

## Core Modules

- Attendee profile and account management
- Campus event creation, approval, publication, editing, and cancellation
- Ticket tiers with capacity and price in Philippine centavos
- Ticket order creation and payment status
- Email verification, Google Identity Services sign-in, and Xendit sandbox checkout
- Unique ticket UUID generation
- QR ticket verification and one-time `USED` status
- Sales and revenue summaries

## PostgreSQL Setup

Create this database in pgAdmin:

```text
Campus_Event_Booking_&_Ticketing
```

The Spring configuration is at `backend/src/main/resources/application.properties`.
Local credentials are development values only. Do not commit production secrets.

## Backend Setup

Requirements:

- Java 25 or newer
- Maven
- PostgreSQL 18 or compatible

```powershell
cd backend
$env:DB_PASSWORD = "<your-local-postgres-password>"
$env:JWT_SECRET = "<at-least-32-random-bytes>"
$env:SEED_SUPER_ADMIN_PASSWORD = "<local-super-admin-password>"
$env:SEED_ORGANIZER_PASSWORD = "<local-organizer-password>"
$env:SEED_ATTENDEE_PASSWORD = "<local-attendee-password>"
.\mvnw.cmd spring-boot:run
```

`AUTH_COOKIE_SECURE` defaults to `false` for local HTTP. Set it to `true` behind HTTPS. Demo account/event seeding is opt-in (`SEED_DEMO_DATA=true`); keep it disabled in production.

The backend runs at `http://127.0.0.1:3002/api`.

## Frontend Setup

```powershell
cd frontend
npm install
npm run dev
```

The frontend runs at `http://127.0.0.1:3000`.

Nuxt proxies `/api/**` to the Spring Boot backend.

## Seed Accounts

| Nickname          | Email                    | Password        | Role            |
| ----------------- | ------------------------ | --------------- | --------------- |
| `super_admin`     | `super.admin@campus.edu` | `SEED_SUPER_ADMIN_PASSWORD` | Super Admin |
| `super_admin_2`   | `super.admin2@campus.edu` | `SEED_SUPER_ADMIN_PASSWORD` | Super Admin |
| `super_admin_3`   | `super.admin3@campus.edu` | `SEED_SUPER_ADMIN_PASSWORD` | Super Admin |
| `event_organizer` | `organizer@campus.edu`   | `SEED_ORGANIZER_PASSWORD`  | Event Organizer |
| `event_organizer_2` | `organizer2@campus.edu` | `SEED_ORGANIZER_PASSWORD` | Event Organizer |
| `event_organizer_3` | `organizer3@campus.edu` | `SEED_ORGANIZER_PASSWORD` | Event Organizer |
| `campus_attendee` | `attendee@campus.edu`    | `SEED_ATTENDEE_PASSWORD`   | Attendee |
| `campus_attendee_2` | `attendee2@campus.edu` | `SEED_ATTENDEE_PASSWORD` | Attendee |
| `campus_attendee_3` | `attendee3@campus.edu` | `SEED_ATTENDEE_PASSWORD` | Attendee |

Set the corresponding environment variables before starting the backend. All three demo accounts for each role share that role's local seed password. Login uses email; the username/nickname is displayed after sign-in.

## Validation

Username:

```text
^[A-Za-z0-9_]{3,20}$
```

Password:

```text
^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)[A-Za-z\d@$!%*?&#]{8,64}$
```

## Main API Routes

| Method | Route                              | Access                   |
| ------ | ---------------------------------- | ------------------------ |
| POST   | `/api/auth/register`               | Public                   |
| POST   | `/api/auth/login`                  | Public                   |
| POST   | `/api/auth/logout`                 | Authenticated            |
| GET    | `/api/me`                          | Authenticated            |
| GET    | `/api/campus-events/published`     | Public                   |
| POST   | `/api/campus-events/:id/approve`   | Super Admin              |
| POST   | `/api/campus-events/:id/reject`    | Super Admin              |
| GET    | `/api/campus-events/reports/sales` | Organizer or Super Admin |
| POST   | `/api/ticket-orders/verify`        | Organizer or Super Admin |

## Security

- Role checks run on Spring Security backend endpoints.
- Passwords are BCrypt hashed.
- JWT is stored in an HttpOnly session cookie.
- PostgreSQL queries use JPA repositories.
- Frontend input is validated before requests and backend DTOs validate again.

# IT-109
