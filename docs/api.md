# API Guide

The API base URL is `http://localhost:8081/api` for local development. Except for `/auth/register`, `/auth/login`, `/auth/refresh`, and `/auth/logout`, send the JWT in the `Authorization` header. The API returns JSON; timestamps use UTC ISO-8601 values. Errors follow a consistent `ApiErrorResponse` schema (`timestamp`, `status`, `error`, `message`, `path`, `fieldErrors`).

## Register, Sign In, and Token Rotation

Public registration always creates a `USER`; clients cannot select their role. Passwords must be 8–72 characters and include at least one uppercase letter, one lowercase letter, one digit, and one special character. Duplicate email addresses return `409 Conflict`.

```powershell
$Api = 'http://localhost:8081/api'
$registration = @{
  name = 'Jamie Chen'
  email = 'jamie@example.com'
  password = 'StrongPassword!2026'
} | ConvertTo-Json

$account = Invoke-RestMethod -Uri "$Api/auth/register" -Method Post `
  -ContentType 'application/json' -Body $registration
$Token = $account.token
$RefreshToken = $account.refreshToken
$Headers = @{ Authorization = "Bearer $Token" }
```

- `POST /auth/login`: returns `{ token, refreshToken, expiresIn, user }`. Repeated wrong passwords lock the account (`423 Locked`); excessive attempts per IP return `429 Too Many Requests` with `Retry-After`.
- `POST /auth/refresh`: accepts `{ "refreshToken": "..." }`, rotates the refresh token, and issues a fresh access token. Reusing a revoked refresh token invalidates all user sessions (`401 Unauthorized`).
- `POST /auth/logout`: accepts `{ "refreshToken": "..." }` and revokes that refresh token.
- `POST /auth/logout-all`: authenticated; revokes all active refresh tokens and increments the user's `tokenVersion`.
- `POST /auth/change-password`: authenticated; verifies `currentPassword`, enforces strong `newPassword`, revokes prior sessions, and returns new tokens.
- `GET /auth/me` and `PUT /auth/me`: view or update the authenticated user's profile name.

## Tickets

Create a ticket with `POST /tickets`:

```powershell
$ticketBody = @{
  title = 'Cannot access my account'
  description = 'Password reset link has expired.'
  category = 'Account access'
  priority = 'HIGH'
} | ConvertTo-Json

$ticket = Invoke-RestMethod -Uri "$Api/tickets" -Method Post `
  -Headers $Headers -ContentType 'application/json' -Body $ticketBody
```

Ticket statuses are `OPEN`, `IN_PROGRESS`, `WAITING`, `RESOLVED`, and `CLOSED`. Priorities are `LOW`, `MEDIUM`, `HIGH`, and `URGENT`. New tickets start as `OPEN` with an automatic SLA `dueAt` target (`URGENT`: 4h, `HIGH`: 24h, `MEDIUM`: 72h, `LOW`: 7d).

- `GET /tickets/{id}` returns ticket details including `dueAt`, `resolvedAt`, `resolutionNote`, and `slaBreached`.
- `PUT /tickets/{id}` updates `title`, `description`, `category`, `priority`, and (for agents only) `status` and `resolutionNote`. Users cannot edit `RESOLVED` or `CLOSED` tickets (`409 Conflict`).
- `DELETE /tickets/{id}` deletes a ticket. A `USER` can delete only their own `OPEN` ticket; an `AGENT` can delete any ticket.
- `GET /tickets` supports `q` (wildcard-escaped search), `status`, `priority`, `category`, `assignedToMe`, `unassigned`, `slaBreached`, `sortBy` (`updatedAt`, `createdAt`, `priority`, `status`, `dueAt`), `sortDir` (`asc`, `desc`), `page`, and `size` (capped at 100).

A `USER` only sees tickets they created. Attempts to access another user's ticket return `404 Not Found`.

## Agent Actions

Only an `AGENT` may assign tickets, change status, list agents, view/post internal notes, or export CSV:

- `PUT /tickets/{id}/assignment` with `{ "agentId": 1 }` (or `null` to unassign).
- `GET /agents` lists assignable agents (`403 Forbidden` for `USER`).
- `GET /tickets/export` downloads a formula-injection-safe CSV export of matching tickets (`403 Forbidden` for `USER`).

## Comments, Activity, and Dashboard

- `GET /tickets/{id}/comments` lists comments; `POST` with `{ "body": "...", "internalNote": false }` adds a comment. Setting `internalNote: true` is restricted to `AGENT`s and hidden from `USER`s.
- `GET /tickets/{id}/activity` returns chronological audit events (internal-note events are hidden from `USER`s).
- `GET /dashboard` returns role-scoped counts (`total`, `open`, `inProgress`, `waiting`, `resolved`, `closed`, `unassigned`, `assignedToMe`, `slaBreached`, `avgResolutionHours`, `byCategory`, `byPriority`).
