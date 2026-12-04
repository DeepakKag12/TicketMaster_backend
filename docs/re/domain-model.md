# Reverse Engineering: Domain Model & Catalog Schema

## 1. Public Observation Summary
Ticketmaster's Discovery API v2 models live entertainment around four canonical normalized entities: **Events**, **Attractions** (artists, sports teams, performers), **Venues** (physical locations with timezone & coordinates), and **Classifications** (segment/category → genre → subgenre). BookMyShow layers on city-scoped discovery and venue-grouped showtime grids so multi-date/multi-venue schedules remain scannable.

## 2. Inferred Entities, Statuses & Relationships
1. **Geographic Hierarchy (`cities` → `venues`):**
   - `cities`: `id`, `name`, `slug`, `state`, `country_code`, `is_popular`, `display_order`.
   - `venues`: `id`, `city_id`, `name`, `slug`, `address`, `latitude`, `longitude`, `timezone` (e.g. `Asia/Kolkata`), `parking_info`, `accessibility_info`, `total_capacity`, `layout_metadata` (JSONB describing stage/pitch shape and map viewport).
2. **Venue Seating Manifest (`venue_sections` → `seats`):**
   - `venue_sections`: `id`, `venue_id`, `name`, `tier_type` (`VIP`, `GOLD`, `SILVER`, `BALCONY`, `GENERAL`), `base_price_minor_units` (`BIGINT`), `currency`, `color_hex`, `display_order`, `kind` (`RESERVED`, `GENERAL_ADMISSION`), `ga_capacity`.
   - `seats`: `id`, `section_id`, `row_label`, `seat_number`, `seat_type` (`REGULAR`, `AISLE`, `WHEELCHAIR`, `VIP`), `grid_x`, `grid_y`.
3. **Attractions & Events (`attractions` ↔ `event_attractions` ↔ `events`):**
   - `attractions`: `id`, `name`, `slug`, `bio`, `primary_genre`, `image_url`, `banner_url`, `social_links` (JSONB), `search_vector` (`tsvector`).
   - `events`: `id`, `organizer_id`, `title`, `slug`, `description`, `category` (`CONCERTS`, `MOVIES`, `SPORTS`, `COMEDY`, `THEATRE`, `WORKSHOPS`), `genre`, `language`, `duration_mins`, `age_rating`, `poster_url`, `banner_url`, `tags` (`TEXT[]`), `is_high_demand`, `ticket_limit_per_order`, `info`, `please_note`, `accessibility_info`, `on_sale_at`, `status` (`ON_SALE`, `OFF_SALE`, `SOLD_OUT`, `CANCELLED`, `POSTPONED`, `RESCHEDULED`), `search_vector` (`tsvector`).
   - `event_attractions`: composite key `(event_id, attraction_id)` with `billing_order` (headliner = 1).
4. **Showtimes & Materialized Seat Inventory (`showtimes` → `show_seats`):**
   - `showtimes`: `id`, `event_id`, `venue_id`, `start_time` (`TIMESTAMPTZ` UTC), `end_time`, `booking_opens_at`, `dynamic_pricing_enabled`, `status` (`SCHEDULED`, `ON_SALE`, `SOLD_OUT`, `CANCELLED`, `POSTPONED`).
   - `show_seats`: `id`, `showtime_id`, `seat_id`, `status` (`AVAILABLE`, `LOCKED`, `BOOKED`, `BLOCKED`), `locked_by_user_id`, `locked_until`, `current_price_minor_units`, `currency`, `version` (`BIGINT` optimistic lock).
   - Partial unique index on `show_seats(showtime_id, seat_id) WHERE status = 'BOOKED'` plus `UNIQUE(showtime_id, seat_id)` guarantees a seat cannot be double-booked at the DB level.
5. **Supporting Tables (Phase 1):**
   - `users`, `refresh_tokens`, `password_reset_tokens`, `oauth_accounts`, `favorites`, `audit_logs`, `idempotency_records`.

## 3. Verified vs Assumed
| Aspect | Status | Source / Basis |
| :--- | :--- | :--- |
| Discovery API canonical entities (`events`, `attractions`, `venues`, `classifications`) & status codes (`onsale`, `offsale`, `canceled`, `postponed`, `rescheduled`) | **Verified** | Ticketmaster Discovery API v2 public docs |
| Event metadata fields: `ticketLimit`, `info`, `pleaseNote`, `accessibility`, `priceRanges`, `dates.start` | **Verified** | Ticketmaster Discovery API v2 schema docs |
| BookMyShow venue-grouped showtimes per event + city scoping | **Verified** | BookMyShow public UI behavior |
| Materialized `show_seats` table + `BIGINT` minor units + `pg_trgm` / `tsvector` GIN indexing | **Assumed** | ShowPass relational concurrency & FTS architecture |
