# Design: Organizer Studio

## Goals
Enable authenticated `ORGANIZER` (scoped to their own resources) and `ADMIN` users to manage their organizer profile, create venues with physical sections/seats, create/edit events and showtimes, upload posters via `ImageStorage`, inspect live inventory & revenue analytics, and export attendee/sales CSVs.

## Schema (`V5__organizer_presale.sql`)
- `organizer_profiles (user_id PK FK users, display_name, support_email, gstin, verification_status, created_at, updated_at)`
- Uses existing `venues`, `sections`, `seats`, `events`, `showtimes`, `show_seats` tables.

## Ports & Adapters
- `ImageStorage` (domain port) -> `LocalImageStorageAdapter` (stores validated PNG/JPEG/WEBP bytes under `./storage/posters/{uuid}.{ext}` and returns `/api/v1/assets/posters/{uuid}.{ext}`; `/api/v1/assets/**` serves files safely with path-traversal protection).
- `OrganizerStore` (domain port) -> `JdbcOrganizerStoreAdapter` (profile CRUD, organizer events/showtimes/venues, analytics aggregations over `orders`, `order_items`, `tickets`, `show_seats`, and CSV rows).

## Endpoints (`/api/v1/organizer/...`)
- `GET /api/v1/organizer/profile` / `PUT /api/v1/organizer/profile`
- `GET /api/v1/organizer/venues` / `POST /api/v1/organizer/venues` (creates venue + sections + seats)
- `GET /api/v1/organizer/events` / `POST /api/v1/organizer/events` / `PATCH /api/v1/organizer/events/{eventId}`
- `POST /api/v1/organizer/events/{eventId}/showtimes` (materializes `show_seats` for all physical seats of the venue)
- `GET /api/v1/organizer/events/{eventId}/analytics` (tickets sold, remaining, revenue breakdown, per-showtime & per-section stats, daily sales)
- `GET /api/v1/organizer/events/{eventId}/export.csv` (`text/csv` attendee & order report)
- `POST /api/v1/organizer/uploads/poster` (multipart image upload -> returns public asset URL)

## Authorization & Audit
Every organizer endpoint requires `Role.ORGANIZER` or `Role.ADMIN`, and checks `event.organizerId.equals(currentUserId)` unless `ADMIN`. All create/update/export actions log to `audit_logs`.
