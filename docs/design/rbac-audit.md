# Design: RBAC & Audit Trail

## Goals
Enforce strict least-privilege RBAC across Fan (`USER`), Event Owner (`ORGANIZER`), Gate Staff (`SCANNER` via `event_staff` + optional `SCANNER` user role), and Platform Admin (`ADMIN`), while recording all sensitive mutations to `audit_logs`.

## Role Model
- `users.role` (`V5__organizer_presale.sql` updates `chk_users_role` to allow `'USER', 'ORGANIZER', 'SCANNER', 'ADMIN'`).
- `Role` enum adds `SCANNER`.
- `event_staff` grants per-event gate scanner authorization to `SCANNER` users (or any user assigned by the organizer).
- `Authorizer` adds `requireEventOwnerOrAdmin(UUID organizerId)` and `requireGateAccess(UUID eventId)`.

## Admin Endpoints (`/api/v1/admin/...`, `Role.ADMIN` only)
- `GET /api/v1/admin/overview` (platform counts: users, organizers, events, orders, revenue, audit events)
- `GET /api/v1/admin/organizers` & `PATCH /api/v1/admin/organizers/{userId}/status` (`APPROVED` | `SUSPENDED` | `PENDING`)
- `GET /api/v1/admin/events` & `PATCH /api/v1/admin/events/{eventId}/moderation` (`ACTIVE` | `SUSPENDED`)
- `GET /api/v1/admin/audit-logs` (paginated filterable audit stream by action/actor/targetType)

## Audit Events Recorded
- `ORGANIZER_PROFILE_UPDATED`, `ORGANIZER_VENUE_CREATED`, `ORGANIZER_EVENT_CREATED`, `ORGANIZER_EVENT_UPDATED`, `ORGANIZER_SHOWTIME_CREATED`, `ORGANIZER_PRESALE_CREATED`, `ORGANIZER_STAFF_ASSIGNED`, `ORGANIZER_CSV_EXPORTED`
- `GATE_CHECK_IN_VALID`, `GATE_CHECK_IN_REJECTED`, `GATE_OFFLINE_SYNC`
- `ADMIN_ORGANIZER_STATUS_CHANGED`, `ADMIN_EVENT_MODERATED`
- Existing `ORDER_CONFIRMED`, `ORDER_REFUNDED`, `TICKET_TRANSFERRED`, `RESALE_LISTED`, `EVENT_CANCELLED`
