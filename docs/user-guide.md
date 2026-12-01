# Relay User Guide

## Access and Roles

Open the frontend at `http://localhost:4000` for local development. Create an account with **Create an account** or sign in with an existing email and password. Public registration always creates a `USER` account and requires a strong password (8–72 characters with uppercase, lowercase, number, and special character).

Open **Security & profile** in the sidebar (or click your avatar) to update your display name, change your password, or sign out of all active devices.

An operator creates the first agent by setting `BOOTSTRAP_AGENT_EMAIL`, `BOOTSTRAP_AGENT_PASSWORD`, and optionally `BOOTSTRAP_AGENT_NAME` before starting the API. Never allow users to choose `AGENT` during public registration.

## Customer Workflow

1. Sign in as a `USER`.
2. Select **New ticket** and enter a subject, details, category, and priority. New tickets start in `OPEN` status with an automatic SLA deadline.
3. Select **My tickets** to search, filter, sort, and paginate through your tickets.
4. Open a ticket to track its SLA status, read agent replies and resolution summaries, post comments, or edit details while `OPEN` or `WAITING`.
5. Customers cannot change ticket status, assign agents, or see internal agent notes. A customer can delete their own ticket only while its status is `OPEN`.

## Agent Workflow

1. Sign in with an `AGENT` account.
2. Review the **Overview** dashboard for queue KPIs, SLA alerts, average resolution time, and category/priority breakdowns.
3. Use quick queue tabs (**All**, **Assigned to me**, **Unassigned**, **SLA overdue**), search/filters, sorting, or **Export CSV**.
4. Open a ticket to assign an agent (or click **Me** for quick self-assignment), update status/priority, add a resolution summary, or post an **Internal note** visible only to agents.

## Status and Priority Values

- Statuses: `OPEN`, `IN_PROGRESS`, `WAITING`, `RESOLVED`, `CLOSED`
- Priorities (with SLA targets): `URGENT` (4h), `HIGH` (24h), `MEDIUM` (72h), `LOW` (7d)
