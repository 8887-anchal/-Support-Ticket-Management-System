# Relay Support Desk

A support-ticket application with a Spring Boot REST API, MySQL persistence, JWT + refresh-token authentication, and a React/Vite frontend.

See the [user guide](docs/user-guide.md) for customer and agent workflows, the [API guide](docs/api.md) for request examples, and [CONTRIBUTING.md](CONTRIBUTING.md) for GitHub setup and contribution instructions.

## Features

- **Authentication & Security**:
  - Account registration (`USER` role only) with strong password enforcement (8–72 chars with uppercase, lowercase, number, and special character).
  - Stateless signed JWT access tokens (`15m` default) paired with SHA-256 hashed rotating refresh tokens (`7d` default) and automatic reuse detection.
  - Token-version invalidation on password change and "Sign out all devices" (`/api/auth/logout-all`).
  - Brute-force protection: sliding-window per-IP rate limiting (`429 Too Many Requests`) and temporary account lockout after repeated failed logins (`423 Locked`).
  - BCrypt (cost 12) password hashing, HTTP security headers (`X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy`, `Permissions-Policy`), and strict RBAC + ownership enforcement.
- **Ticketing & Agent Operations**:
  - `USER` accounts can create, search, filter, sort, view, edit (`OPEN`/`WAITING`), and delete (`OPEN`) their own tickets.
  - `AGENT` accounts can view the full queue (`All`, `Assigned to me`, `Unassigned`, `SLA overdue`), assign agents, change status/priority, record resolution summaries, post internal agent-only notes, and export formula-safe CSV reports.
  - Automatic SLA target deadlines (`URGENT`: 4h, `HIGH`: 24h, `MEDIUM`: 72h, `LOW`: 7d) with overdue indicators.
  - Dashboard analytics with status counts, SLA alerts, average resolution time, and category/priority breakdowns.
  - Full chronological activity audit trail and comments timeline.

## Local Setup

Prerequisites: Java 21, Docker Desktop with Compose, and Node.js 20 or newer.

### Run the frontend in Docker

Build and start the frontend from the repository root:

```powershell
docker compose -f "Support Ticket Management System-backend/compose.yaml" up --build frontend
```

Open `http://localhost:4000`. The frontend image uses `VITE_API_URL` at build time and defaults to `http://localhost:8081/api`, so the backend must be reachable at that address from your browser. To use a different backend, set `VITE_API_URL` in the environment before building.

1. Start MySQL from the repository root:

   ```powershell
   docker compose -f "Support Ticket Management System-backend/compose.yaml" up -d mysql
   ```

   Wait until the MySQL container is healthy. By default `application.properties` connects to `jdbc:mysql://localhost:3308/support_ticket_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` with `root` / `root123` (or override `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` via environment variables).

2. Start the API in a separate PowerShell terminal (with Java 21):

   ```powershell
   cd "Support Ticket Management System-backend"
   $env:BOOTSTRAP_AGENT_EMAIL = "agent@example.com"
   $env:BOOTSTRAP_AGENT_PASSWORD = "AgentPassword!2026"
   $env:BOOTSTRAP_AGENT_NAME = "Support Agent"
   $secretBytes = New-Object byte[] 32
   $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
   $rng.GetBytes($secretBytes)
   $env:JWT_SECRET = [Convert]::ToBase64String($secretBytes)
   $rng.Dispose()
   .\mvnw.cmd spring-boot:run
   ```

   The bootstrap agent is created only when the configured email is not already registered. Omit the bootstrap variables to run without an agent account. `JWT_SECRET` is required (at least 32 UTF-8 bytes) and should be generated separately for every environment; do not commit it.

3. Start the frontend in another terminal:

   ```powershell
   cd ticket-frontend
   Copy-Item .env.example .env.local
   # If the API uses port 8081, set VITE_API_URL in .env.local to http://localhost:8081/api
   npm install
   npm run dev
   ```

   Open `http://localhost:4000`. Create a normal account in the UI or sign in as the configured bootstrap agent to access the agent queue.

## Configuration

The API listens on port `8081` by default. Runtime settings are environment-driven:

| Variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8081` | HTTP listener port |
| `DATABASE_URL` | `jdbc:mysql://localhost:3308/support_ticket_db?...` | JDBC URL |
| `DATABASE_USERNAME` | `root` | MySQL user |
| `DATABASE_PASSWORD` | `root123` | MySQL password |
| `JWT_SECRET` | required; min 32 bytes | HMAC signing secret; generate a unique value per environment |
| `JWT_EXPIRATION_MS` | `900000` (15m) | Access token lifetime in milliseconds |
| `JWT_REFRESH_EXPIRATION_MS` | `604800000` (7d) | Refresh token lifetime in milliseconds |
| `MAX_FAILED_LOGIN_ATTEMPTS` | `5` | Consecutive failed logins before temporary lockout |
| `LOCK_DURATION_MINUTES` | `15` | Lockout duration in minutes |
| `AUTH_RATE_LIMIT_PER_MINUTE` | `30` | Auth endpoint rate-limit ceiling configuration |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4000,https://support-ticket-management-system-drab.vercel.app` | Comma-separated exact browser origins |
| `BOOTSTRAP_AGENT_EMAIL` | empty | Optional first agent email |
| `BOOTSTRAP_AGENT_PASSWORD` | empty | Optional first agent password (12–72 chars, upper/lower/digit/special) |
| `BOOTSTRAP_AGENT_NAME` | empty | Optional first agent display name |

To make an existing account an agent in a local development database, first register it in the application, then run:

```powershell
docker compose -f "Support Ticket Management System-backend/compose.yaml" exec mysql mysql -uroot -proot123 support_ticket_db -e "UPDATE app_users SET role='AGENT' WHERE email='agent@example.com';"
```

Sign out and back in after changing the role. Do not expose a public role selector in registration; only trusted operators should grant `AGENT` access.

## API Overview

All routes are under `/api`. Except for `/auth/register`, `/auth/login`, `/auth/refresh`, and `/auth/logout`, send `Authorization: Bearer <token>`.
See the [API guide](docs/api.md) for sample requests and payload details.

| Method | Route | Access |
| --- | --- | --- |
| `POST` | `/auth/register` | Public; creates `USER` |
| `POST` | `/auth/login` | Public; rate-limited + lockout-protected |
| `POST` | `/auth/refresh` | Public; rotates refresh token |
| `POST` | `/auth/logout` | Public; revokes refresh token |
| `POST` | `/auth/logout-all` | Authenticated; revokes all sessions |
| `POST` | `/auth/change-password` | Authenticated; rotates tokens & revokes prior sessions |
| `GET`, `PUT` | `/auth/me` | Authenticated; view or update profile name |
| `GET` | `/tickets` | Authenticated; `q`, `status`, `priority`, `category`, `assignedToMe`, `unassigned`, `slaBreached`, `sortBy`, `sortDir`, `page`, `size` |
| `GET` | `/tickets/export` | Agent only; downloads CSV report |
| `POST` | `/tickets` | Authenticated |
| `GET`, `PUT`, `DELETE` | `/tickets/{id}` | Owner or agent; user edit limited to open/waiting; user delete limited to open |
| `PUT` | `/tickets/{id}/assignment` | Agent only |
| `GET`, `POST` | `/tickets/{id}/comments` | Ticket owner or agent (`internalNote` is agent-only) |
| `GET` | `/tickets/{id}/activity` | Ticket owner or agent (internal activity hidden from users) |
| `GET` | `/dashboard` | Authenticated; role-scoped analytics |
| `GET` | `/agents` | Agent only |

Ticket status values are `OPEN`, `IN_PROGRESS`, `WAITING`, `RESOLVED`, and `CLOSED`; priorities are `LOW`, `MEDIUM`, `HIGH`, and `URGENT`.

## Tests

The backend tests use an in-memory H2 database and do not require Docker/MySQL:

```powershell
cd "Support Ticket Management System-backend"
.\mvnw.cmd test
```

Build the frontend with `cd ticket-frontend; npm run build`.

## Vercel Deployment

The frontend is Vercel-ready. Create a Vercel project connected to this repository and use:

- Root directory: `ticket-frontend`
- Framework preset: Vite
- Build command: `npm run build`
- Output directory: `dist`
- Environment variable: `VITE_API_URL=https://<your-public-backend-host>/api`

The deployed Vercel origin is `https://support-ticket-management-system-drab.vercel.app`. Set the backend's `CORS_ALLOWED_ORIGINS` to that exact origin (plus any local/preview origins needed), and redeploy the backend. The backend must be publicly reachable over HTTPS; a local `localhost` URL cannot be used by Vercel visitors. After setting or changing Vercel environment variables, redeploy the frontend. The included `vercel.json` configures SPA rewrites and security headers.

For GitHub publishing steps and the checked-in CI workflow, see [CONTRIBUTING.md](CONTRIBUTING.md).

## Submission Links

GitHub repository: https://github.com/8887-anchal/-Support-Ticket-Management-System

Vercel frontend URL: https://support-ticket-management-system-drab.vercel.app

Backend/API URL: not publicly deployed yet. The Vercel frontend needs a public HTTPS backend configured as `VITE_API_URL` before registration/login can work from the hosted site.
