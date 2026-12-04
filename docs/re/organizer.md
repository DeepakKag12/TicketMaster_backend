# Reverse-Engineering Study: Organizer Studio

## Scope & Guardrails
Observed from public promoter/event-management platform conventions (Ticketmaster Organizer/Eventbrite/BookMyShow Partner public docs & onboarding). No proprietary code, private portals, or internal metrics were accessed.

## Verified Public Concepts
1. **Promoter Profile & Onboarding:** Organizers maintain a legal/display brand name, support contact email, GST/tax registration identifier, and payout settlement status.
2. **Event & Showtime Lifecycle:** Events transition from `DRAFT` -> `PUBLISHED` (`ON_SALE`) -> `CANCELLED` / `POSTPONED` / `RESCHEDULED` / `COMPLETED`. Showtimes bind an event to a venue, start/end timestamps, door open time, and per-event high-demand/waiting-room flags.
3. **Section & Tier Inventory:** Each venue has fixed physical sections (`RESERVED` with rows/seats or `GA` with capacity), and showtimes map sections to price tiers and capacities.
4. **Inventory & Sales Reporting:** Organizers view real-time tickets sold vs remaining capacity, gross revenue, net revenue (excluding platform fees/GST), active holds count, and can export attendee/sales CSV reports.

## Assumed / Inferred Architecture
- **Multi-Tenant Isolation:** Every event row carries `organizer_id`; organizer endpoints enforce `organizer_id = currentUserId` unless the caller holds `ADMIN`.
- **Venue Creation:** While catalog venues are seeded, organizers can create custom venues with structured section/row/seat definitions that materialize `sections` + `seats` and auto-generate `show_seats` when a showtime is scheduled.
- **Image Uploads (`ImageStorage` port):** Posters and banners are uploaded via a storage port (`LocalImageStorageAdapter` in dev writing to `./storage/posters`, swappable for S3/R2 in prod) and served under `/api/v1/assets/**`.
- **CSV Export:** Streaming/in-memory CSV generation of order items and check-in statuses scoped strictly to the organizer's own event.
