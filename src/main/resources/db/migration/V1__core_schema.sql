-- Core ShowPass Schema (Phase 1B): Auth, Catalog, Venues, Seating Manifest, Favorites, Audit & Idempotency
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Geographic Cities
CREATE TABLE cities (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name          VARCHAR(100) NOT NULL,
    slug          VARCHAR(100) NOT NULL UNIQUE,
    state         VARCHAR(100) NOT NULL,
    country_code  VARCHAR(2) NOT NULL DEFAULT 'IN',
    latitude      DOUBLE PRECISION NOT NULL,
    longitude     DOUBLE PRECISION NOT NULL,
    is_popular    BOOLEAN NOT NULL DEFAULT FALSE,
    display_order INT NOT NULL DEFAULT 100,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. Users & Authentication
CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    full_name     VARCHAR(120) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255),
    phone         VARCHAR(32),
    role          VARCHAR(32) NOT NULL,
    saved_city_id UUID REFERENCES cities(id),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ORGANIZER', 'ADMIN'))
);

CREATE UNIQUE INDEX ux_users_email_lower ON users (LOWER(email));
CREATE INDEX idx_users_saved_city ON users (saved_city_id);

CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    family_id   UUID NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    rotated_at  TIMESTAMPTZ,
    revoked_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_family_id ON refresh_tokens (family_id);

CREATE TABLE password_reset_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash  VARCHAR(128) NOT NULL UNIQUE,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_password_reset_user_id ON password_reset_tokens (user_id);

CREATE TABLE oauth_accounts (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider         VARCHAR(32) NOT NULL,
    provider_user_id VARCHAR(255) NOT NULL,
    email            VARCHAR(255),
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ux_oauth_provider_sub UNIQUE (provider, provider_user_id)
);

CREATE INDEX idx_oauth_accounts_user_id ON oauth_accounts (user_id);

-- 3. Venues, Sections & Physical Seat Manifest
CREATE TABLE venues (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    city_id            UUID NOT NULL REFERENCES cities(id),
    name               VARCHAR(160) NOT NULL,
    slug               VARCHAR(180) NOT NULL UNIQUE,
    address            TEXT NOT NULL,
    latitude           DOUBLE PRECISION NOT NULL,
    longitude          DOUBLE PRECISION NOT NULL,
    timezone           VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata',
    parking_info       TEXT,
    accessibility_info TEXT,
    total_capacity     INT NOT NULL,
    layout_metadata    JSONB NOT NULL DEFAULT '{}'::jsonb,
    search_vector      TSVECTOR,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_venues_city_id ON venues (city_id);
CREATE INDEX idx_venues_search_vector ON venues USING GIN (search_vector);
CREATE INDEX idx_venues_name_trgm ON venues USING GIN (name gin_trgm_ops);

CREATE TABLE venue_sections (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    venue_id               UUID NOT NULL REFERENCES venues(id) ON DELETE CASCADE,
    name                   VARCHAR(100) NOT NULL,
    tier_type              VARCHAR(32) NOT NULL,
    base_price_minor_units BIGINT NOT NULL,
    currency               VARCHAR(3) NOT NULL DEFAULT 'INR',
    color_hex              VARCHAR(16) NOT NULL,
    display_order          INT NOT NULL,
    kind                   VARCHAR(32) NOT NULL,
    ga_capacity            INT,
    CONSTRAINT chk_venue_sections_tier CHECK (tier_type IN ('VIP', 'GOLD', 'SILVER', 'BALCONY', 'GENERAL')),
    CONSTRAINT chk_venue_sections_kind CHECK (kind IN ('RESERVED', 'GENERAL_ADMISSION'))
);

CREATE INDEX idx_venue_sections_venue_id ON venue_sections (venue_id, display_order);

CREATE TABLE seats (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    section_id  UUID NOT NULL REFERENCES venue_sections(id) ON DELETE CASCADE,
    row_label   VARCHAR(16) NOT NULL,
    seat_number VARCHAR(16) NOT NULL,
    seat_type   VARCHAR(32) NOT NULL,
    grid_x      INT NOT NULL,
    grid_y      INT NOT NULL,
    CONSTRAINT chk_seats_type CHECK (seat_type IN ('REGULAR', 'AISLE', 'WHEELCHAIR', 'VIP')),
    CONSTRAINT ux_seats_section_row_num UNIQUE (section_id, row_label, seat_number)
);

CREATE INDEX idx_seats_section_id ON seats (section_id, grid_y, grid_x);

-- 4. Attractions & Events
CREATE TABLE attractions (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name          VARCHAR(160) NOT NULL,
    slug          VARCHAR(180) NOT NULL UNIQUE,
    bio           TEXT NOT NULL,
    primary_genre VARCHAR(80) NOT NULL,
    image_url     TEXT NOT NULL,
    banner_url    TEXT NOT NULL,
    social_links  JSONB NOT NULL DEFAULT '{}'::jsonb,
    search_vector TSVECTOR,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_attractions_search_vector ON attractions USING GIN (search_vector);
CREATE INDEX idx_attractions_name_trgm ON attractions USING GIN (name gin_trgm_ops);

CREATE TABLE events (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organizer_id           UUID NOT NULL REFERENCES users(id),
    title                  VARCHAR(200) NOT NULL,
    slug                   VARCHAR(220) NOT NULL UNIQUE,
    description            TEXT NOT NULL,
    category               VARCHAR(32) NOT NULL,
    genre                  VARCHAR(80) NOT NULL,
    language               VARCHAR(64) NOT NULL,
    duration_mins          INT NOT NULL,
    age_rating             VARCHAR(32),
    poster_url             TEXT NOT NULL,
    banner_url             TEXT NOT NULL,
    tags                   TEXT[] NOT NULL DEFAULT ARRAY[]::TEXT[],
    is_high_demand         BOOLEAN NOT NULL DEFAULT FALSE,
    ticket_limit_per_order INT NOT NULL DEFAULT 6,
    info                   TEXT,
    please_note            TEXT,
    accessibility_info     TEXT,
    popularity_score       INT NOT NULL DEFAULT 0,
    on_sale_at             TIMESTAMPTZ,
    status                 VARCHAR(32) NOT NULL,
    search_vector          TSVECTOR,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_events_category CHECK (category IN ('CONCERTS', 'MOVIES', 'SPORTS', 'COMEDY', 'THEATRE', 'WORKSHOPS')),
    CONSTRAINT chk_events_status CHECK (status IN ('ON_SALE', 'OFF_SALE', 'SOLD_OUT', 'CANCELLED', 'POSTPONED', 'RESCHEDULED'))
);

CREATE INDEX idx_events_organizer ON events (organizer_id);
CREATE INDEX idx_events_category_status ON events (category, status);
CREATE INDEX idx_events_popularity ON events (popularity_score DESC, id);
CREATE INDEX idx_events_search_vector ON events USING GIN (search_vector);
CREATE INDEX idx_events_title_trgm ON events USING GIN (title gin_trgm_ops);

CREATE TABLE event_attractions (
    event_id      UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    attraction_id UUID NOT NULL REFERENCES attractions(id) ON DELETE CASCADE,
    billing_order INT NOT NULL DEFAULT 1,
    PRIMARY KEY (event_id, attraction_id)
);

CREATE INDEX idx_event_attractions_attraction ON event_attractions (attraction_id, billing_order);

-- 5. Showtimes & Materialized Show Seats
CREATE TABLE showtimes (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id                UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    venue_id                UUID NOT NULL REFERENCES venues(id),
    start_time              TIMESTAMPTZ NOT NULL,
    end_time                TIMESTAMPTZ NOT NULL,
    booking_opens_at        TIMESTAMPTZ NOT NULL,
    dynamic_pricing_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    status                  VARCHAR(32) NOT NULL,
    ga_available_count      INT NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_showtimes_status CHECK (status IN ('SCHEDULED', 'ON_SALE', 'SOLD_OUT', 'CANCELLED', 'POSTPONED'))
);

CREATE INDEX idx_showtimes_event_time ON showtimes (event_id, start_time);
CREATE INDEX idx_showtimes_venue_time ON showtimes (venue_id, start_time);
CREATE INDEX idx_showtimes_start_time ON showtimes (start_time);

CREATE TABLE show_seats (
    id                        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    showtime_id               UUID NOT NULL REFERENCES showtimes(id) ON DELETE CASCADE,
    seat_id                   UUID NOT NULL REFERENCES seats(id),
    status                    VARCHAR(32) NOT NULL,
    locked_by_user_id         UUID REFERENCES users(id),
    locked_until              TIMESTAMPTZ,
    current_price_minor_units BIGINT NOT NULL,
    currency                  VARCHAR(3) NOT NULL DEFAULT 'INR',
    version                   BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_show_seats_status CHECK (status IN ('AVAILABLE', 'LOCKED', 'BOOKED', 'BLOCKED')),
    CONSTRAINT ux_show_seats_showtime_seat UNIQUE (showtime_id, seat_id)
);

CREATE UNIQUE INDEX ux_show_seats_booked
    ON show_seats (showtime_id, seat_id)
    WHERE status = 'BOOKED';

CREATE INDEX idx_show_seats_showtime_status ON show_seats (showtime_id, status);
CREATE INDEX idx_show_seats_locked_until ON show_seats (locked_until) WHERE status = 'LOCKED';

-- 6. Favorites & Follows
CREATE TABLE favorites (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_type VARCHAR(32) NOT NULL,
    target_id   UUID NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_favorites_target_type CHECK (target_type IN ('EVENT', 'ATTRACTION', 'VENUE')),
    CONSTRAINT ux_favorites_user_target UNIQUE (user_id, target_type, target_id)
);

CREATE INDEX idx_favorites_target ON favorites (target_type, target_id);
CREATE INDEX idx_favorites_user_type ON favorites (user_id, target_type, created_at DESC);

-- 7. Audit Logs & Idempotency Records
CREATE TABLE audit_logs (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id    UUID REFERENCES users(id),
    action      VARCHAR(80) NOT NULL,
    target_type VARCHAR(64),
    target_id   UUID,
    metadata    JSONB NOT NULL DEFAULT '{}'::jsonb,
    ip_address  VARCHAR(64),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_created ON audit_logs (created_at DESC);
CREATE INDEX idx_audit_logs_actor ON audit_logs (actor_id, created_at DESC);

CREATE TABLE idempotency_records (
    idempotency_key VARCHAR(128) PRIMARY KEY,
    user_id         UUID REFERENCES users(id),
    request_hash    VARCHAR(128) NOT NULL,
    response_status INT NOT NULL,
    response_body   JSONB NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_idempotency_created ON idempotency_records (created_at);

-- 8. Weighted Full-Text Search Triggers
CREATE OR REPLACE FUNCTION update_events_search_vector() RETURNS trigger AS $$
BEGIN
    NEW.search_vector :=
        setweight(to_tsvector('english', COALESCE(NEW.title, '')), 'A') ||
        setweight(to_tsvector('english', COALESCE(NEW.genre, '') || ' ' || COALESCE(NEW.category, '') || ' ' || array_to_string(COALESCE(NEW.tags, ARRAY[]::TEXT[]), ' ')), 'B') ||
        setweight(to_tsvector('english', COALESCE(NEW.description, '')), 'C');
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_events_search_vector
    BEFORE INSERT OR UPDATE OF title, genre, category, tags, description
    ON events
    FOR EACH ROW EXECUTE FUNCTION update_events_search_vector();

CREATE OR REPLACE FUNCTION update_attractions_search_vector() RETURNS trigger AS $$
BEGIN
    NEW.search_vector :=
        setweight(to_tsvector('english', COALESCE(NEW.name, '')), 'A') ||
        setweight(to_tsvector('english', COALESCE(NEW.primary_genre, '')), 'B') ||
        setweight(to_tsvector('english', COALESCE(NEW.bio, '')), 'C');
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_attractions_search_vector
    BEFORE INSERT OR UPDATE OF name, primary_genre, bio
    ON attractions
    FOR EACH ROW EXECUTE FUNCTION update_attractions_search_vector();

CREATE OR REPLACE FUNCTION update_venues_search_vector() RETURNS trigger AS $$
BEGIN
    NEW.search_vector :=
        setweight(to_tsvector('english', COALESCE(NEW.name, '')), 'A') ||
        setweight(to_tsvector('english', COALESCE(NEW.address, '')), 'B');
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_venues_search_vector
    BEFORE INSERT OR UPDATE OF name, address
    ON venues
    FOR EACH ROW EXECUTE FUNCTION update_venues_search_vector();
