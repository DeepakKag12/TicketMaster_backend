# Design: Domain Model, Flyway Schema & Seeding

## 1. Schema Design (`V1__core_schema.sql`)
- Enables PostgreSQL extension `pg_trgm` for trigram similarity search alongside native `tsvector` GIN full-text search.
- Uses `UUID` primary keys (`gen_random_uuid()` or Java UUID v4), `BIGINT` minor units (`paise`) + `VARCHAR(3) currency` for all monetary amounts, and `TIMESTAMPTZ` UTC for every timestamp.
- **Seat double-booking protection:** `show_seats` enforces `UNIQUE(showtime_id, seat_id)` AND a partial unique index `ux_show_seats_booked` on `(showtime_id, seat_id) WHERE status = 'BOOKED'`, plus `version BIGINT` for optimistic locking.
- **Search vectors:** Trigger-maintained weighted `tsvector` columns (`A` weight on title/name, `B` on genre/city/tags, `C` on description) + GIN indexes + `gin_trgm_ops` trigram indexes on `events.title`, `attractions.name`, `venues.name`.
- **Idempotency & Audit:** `idempotency_records` (with `idempotency_key` PK, `user_id`, `request_hash`, `response_status`, `response_body JSONB`, `created_at`) and `audit_logs` (`actor_id`, `action`, `target_type`, `target_id`, `metadata JSONB`, `ip_address`, `created_at`).

## 2. Programmatic Seed Runner (`com.showpass.infrastructure.seed.CatalogSeeder`)
- Activated strictly under `@Profile("seed")` via `./scripts/seed.sh` (never inside Flyway).
- Idempotent upsert/check-by-slug so running `./scripts/seed.sh` multiple times produces the exact same row counts without errors.
- Seeds:
  - **8+ Indian cities:** Mumbai, Delhi NCR, Bengaluru, Hyderabad, Chennai, Kolkata, Pune, Raipur (with coordinates & `Asia/Kolkata` timezone).
  - **16 venues** across stadiums, arenas, theatres, comedy clubs, and open-air GA grounds, with programmatically generated `venue_sections` (VIP/GOLD/SILVER/BALCONY/GENERAL) and `seats` (aisles, wheelchair seats, coordinates `grid_x`, `grid_y`).
  - **26 attractions** (Coldplay, Arijit Singh, Diljit Dosanjh, Prateek Kuhad, Zakir Khan, Biswa Kalyan Rath, IPL franchises, theatre troupes, filmmakers, workshops).
  - **72 events** across all 6 categories (`CONCERTS`, `SPORTS`, `COMEDY`, `THEATRE`, `WORKSHOPS`, `MOVIES`), varied statuses (`ON_SALE`, `SOLD_OUT`, `CANCELLED`, `POSTPONED`, `OFF_SALE`), `is_high_demand` flags, original inline SVG gradient poster data URLs/assets, multiple upcoming `showtimes`, and materialized `show_seats`.
  - **3 demo accounts:** `user@showpass.dev` (`USER`), `organizer@showpass.dev` (`ORGANIZER`), `admin@showpass.dev` (`ADMIN`) hashed with Argon2 using `DEMO_PASSWORD`.

## 3. SOLID Checklist
- **S:** `CatalogSeeder` delegates layout math to a dedicated `VenueLayoutGenerator` helper; Flyway owns DDL while Java owns business seeding.
- **O:** `VenueLayoutGenerator` supports layout templates (`ARENA`, `STADIUM`, `THEATRE`, `GA_GROUND`) via parameterized geometry specs.
- **L:** Domain entities and enums enforce valid transitions consistently across JPA and native JDBC adapters.
- **I:** Separate read/write repository boundaries per aggregate.
- **D:** Domain entities/VOs/enums remain free of JPA/Hibernate annotations; persistence entities live in `infrastructure.persistence.entity` and map cleanly to domain models.

## 4. Trade-offs
- **Separate domain models vs JPA entities:** Keeping `@Entity` classes inside `infrastructure.persistence.entity` keeps `domain` pure (passing ArchUnit's `no spring/jakarta.persistence in domain` rule) at the minor cost of lightweight mappers.
- **Materializing `show_seats` at showtime creation/seeding:** Enables zero-allocation conditional `UPDATE show_seats SET status='LOCKED' ... WHERE status='AVAILABLE'` concurrency in Phase 2, keeping seating layouts fast (~200–400 seats per seeded venue for realistic responsiveness while remaining fast to seed).
