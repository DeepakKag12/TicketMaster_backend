-- Phase 2 Schema: Seat Holds, General Admission Counters & Transactional Outbox

ALTER TABLE showtimes
    ADD COLUMN availability_version BIGINT NOT NULL DEFAULT 1;

-- Per-section General Admission inventory pool (supports multiple GA zones per showtime safely)
CREATE TABLE showtime_ga_inventory (
    showtime_id  UUID NOT NULL REFERENCES showtimes(id) ON DELETE CASCADE,
    section_id   UUID NOT NULL REFERENCES venue_sections(id) ON DELETE CASCADE,
    capacity     INT NOT NULL CHECK (capacity >= 0),
    sold_or_held INT NOT NULL DEFAULT 0 CHECK (sold_or_held >= 0 AND sold_or_held <= capacity),
    version      BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (showtime_id, section_id)
);

INSERT INTO showtime_ga_inventory (showtime_id, section_id, capacity, sold_or_held, version)
SELECT s.id,
       vs.id,
       vs.ga_capacity,
       CASE WHEN s.status = 'SOLD_OUT' THEN vs.ga_capacity ELSE 0 END,
       0
FROM showtimes s
JOIN venue_sections vs ON vs.venue_id = s.venue_id
WHERE vs.kind = 'GENERAL_ADMISSION'
  AND vs.ga_capacity IS NOT NULL
ON CONFLICT (showtime_id, section_id) DO NOTHING;

-- Temporary exclusive holds with server-enforced TTL
CREATE TABLE seat_holds (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    hold_token    VARCHAR(96) NOT NULL UNIQUE,
    user_id       UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    showtime_id   UUID NOT NULL REFERENCES showtimes(id) ON DELETE CASCADE,
    status        VARCHAR(32) NOT NULL,
    split_warning BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at    TIMESTAMPTZ NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_seat_holds_status CHECK (status IN ('ACTIVE', 'RELEASED', 'EXPIRED', 'CONVERTED'))
);

CREATE INDEX idx_seat_holds_user_showtime_status ON seat_holds (user_id, showtime_id, status);
CREATE INDEX idx_seat_holds_active_expires ON seat_holds (expires_at) WHERE status = 'ACTIVE';

-- Individual reserved show_seats or GA section quantities locked by a hold
CREATE TABLE hold_items (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    hold_id                UUID NOT NULL REFERENCES seat_holds(id) ON DELETE CASCADE,
    show_seat_id           UUID REFERENCES show_seats(id) ON DELETE CASCADE,
    section_id             UUID NOT NULL REFERENCES venue_sections(id) ON DELETE CASCADE,
    quantity               INT NOT NULL CHECK (quantity >= 1),
    unit_price_minor_units BIGINT NOT NULL,
    currency               VARCHAR(3) NOT NULL DEFAULT 'INR',
    CONSTRAINT chk_hold_items_kind CHECK (
        (show_seat_id IS NOT NULL AND quantity = 1) OR
        (show_seat_id IS NULL AND quantity >= 1)
    )
);

CREATE INDEX idx_hold_items_hold_id ON hold_items (hold_id);
CREATE INDEX idx_hold_items_show_seat_id ON hold_items (show_seat_id);

-- Transactional outbox for real-time STOMP seat availability fanout
CREATE TABLE realtime_outbox (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    showtime_id  UUID NOT NULL REFERENCES showtimes(id) ON DELETE CASCADE,
    show_version BIGINT NOT NULL,
    event_type   VARCHAR(32) NOT NULL,
    payload      JSONB NOT NULL,
    status       VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ,
    CONSTRAINT chk_realtime_outbox_type CHECK (event_type IN ('SEAT_LOCKED', 'SEAT_RELEASED', 'SEAT_BOOKED', 'GA_UPDATED')),
    CONSTRAINT chk_realtime_outbox_status CHECK (status IN ('PENDING', 'PUBLISHED'))
);

CREATE INDEX idx_realtime_outbox_pending ON realtime_outbox (status, show_version, created_at)
    WHERE status = 'PENDING';

-- Transactional outbox for reliable email notifications (used in Phase 4+)
CREATE TABLE notification_outbox (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID REFERENCES users(id) ON DELETE SET NULL,
    event_type      VARCHAR(64) NOT NULL,
    payload         JSONB NOT NULL,
    status          VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    attempts        INT NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_notification_outbox_status CHECK (status IN ('PENDING', 'SENT', 'DEAD_LETTER'))
);

CREATE INDEX idx_notification_outbox_pending ON notification_outbox (status, next_attempt_at)
    WHERE status = 'PENDING';
