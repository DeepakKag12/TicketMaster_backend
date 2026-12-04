-- Phase 4: Orders, Payments, Webhook Dedup, Tickets, Transfers, Resale, Notification Outbox extensions

CREATE TABLE orders (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number             VARCHAR(32) NOT NULL UNIQUE,
    user_id                  UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    showtime_id              UUID NOT NULL REFERENCES showtimes(id) ON DELETE RESTRICT,
    hold_id                  UUID REFERENCES seat_holds(id) ON DELETE SET NULL,
    status                   VARCHAR(32) NOT NULL CHECK (status IN ('CREATED', 'PAYMENT_PENDING', 'CONFIRMED', 'FAILED', 'CANCELLED', 'REFUNDED', 'PARTIALLY_REFUNDED')),
    currency                 VARCHAR(8) NOT NULL DEFAULT 'INR',
    base_subtotal_minor      BIGINT NOT NULL CHECK (base_subtotal_minor >= 0),
    dynamic_adjustment_minor BIGINT NOT NULL DEFAULT 0,
    fees_minor               BIGINT NOT NULL DEFAULT 0,
    tax_minor                BIGINT NOT NULL DEFAULT 0,
    discount_minor           BIGINT NOT NULL DEFAULT 0,
    grand_total_minor        BIGINT NOT NULL CHECK (grand_total_minor >= 0),
    promo_code               VARCHAR(64),
    contact_email            VARCHAR(255) NOT NULL,
    contact_phone            VARCHAR(32) NOT NULL,
    payment_intent_id        VARCHAR(128),
    confirmed_at             TIMESTAMPTZ,
    cancelled_at             TIMESTAMPTZ,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_orders_user_created ON orders(user_id, created_at DESC);
CREATE INDEX idx_orders_showtime_status ON orders(showtime_id, status);

CREATE TABLE order_items (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id         UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    show_seat_id     UUID REFERENCES show_seats(id) ON DELETE SET NULL,
    section_id       UUID NOT NULL REFERENCES venue_sections(id) ON DELETE RESTRICT,
    section_name     VARCHAR(128) NOT NULL,
    row_label        VARCHAR(16),
    seat_number      VARCHAR(16),
    quantity         INT NOT NULL DEFAULT 1 CHECK (quantity >= 1),
    unit_price_minor BIGINT NOT NULL CHECK (unit_price_minor >= 0),
    currency         VARCHAR(8) NOT NULL DEFAULT 'INR'
);

CREATE INDEX idx_order_items_order ON order_items(order_id);

CREATE TABLE payments (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id              UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    provider              VARCHAR(32) NOT NULL,
    provider_intent_id    VARCHAR(128) NOT NULL UNIQUE,
    client_secret         VARCHAR(255),
    amount_minor          BIGINT NOT NULL CHECK (amount_minor >= 0),
    refunded_amount_minor BIGINT NOT NULL DEFAULT 0 CHECK (refunded_amount_minor >= 0),
    currency              VARCHAR(8) NOT NULL DEFAULT 'INR',
    status                VARCHAR(32) NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'REFUNDED', 'PARTIALLY_REFUNDED')),
    failure_reason        VARCHAR(255),
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_order ON payments(order_id);

CREATE TABLE payment_webhook_events (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider_event_id VARCHAR(128) NOT NULL UNIQUE,
    event_type        VARCHAR(64) NOT NULL,
    processed_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE tickets (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id          UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    order_item_id     UUID REFERENCES order_items(id) ON DELETE SET NULL,
    owner_user_id     UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    showtime_id       UUID NOT NULL REFERENCES showtimes(id) ON DELETE RESTRICT,
    show_seat_id      UUID REFERENCES show_seats(id) ON DELETE SET NULL,
    section_id        UUID NOT NULL REFERENCES venue_sections(id) ON DELETE RESTRICT,
    section_name      VARCHAR(128) NOT NULL,
    row_label         VARCHAR(16),
    seat_number       VARCHAR(16),
    quantity          INT NOT NULL DEFAULT 1 CHECK (quantity >= 1),
    face_value_minor  BIGINT NOT NULL CHECK (face_value_minor >= 0),
    currency          VARCHAR(8) NOT NULL DEFAULT 'INR',
    ticket_code       VARCHAR(32) NOT NULL UNIQUE,
    qr_secret         VARCHAR(128) NOT NULL,
    status            VARCHAR(32) NOT NULL CHECK (status IN ('ACTIVE', 'USED', 'TRANSFER_PENDING', 'TRANSFERRED', 'RESALE_LISTED', 'CANCELLED', 'REFUNDED')),
    issued_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    used_at           TIMESTAMPTZ
);

CREATE INDEX idx_tickets_owner ON tickets(owner_user_id, status);
CREATE INDEX idx_tickets_order ON tickets(order_id);

CREATE TABLE ticket_transfers (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id           UUID NOT NULL REFERENCES tickets(id) ON DELETE CASCADE,
    from_user_id        UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    to_email            VARCHAR(255) NOT NULL,
    transfer_token      VARCHAR(128) NOT NULL UNIQUE,
    status              VARCHAR(24) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'CANCELLED', 'EXPIRED')),
    accepted_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    expires_at          TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ticket_transfers_ticket ON ticket_transfers(ticket_id, status);

CREATE TABLE resale_listings (
    id                        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id                 UUID NOT NULL REFERENCES tickets(id) ON DELETE CASCADE,
    seller_user_id            UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    showtime_id               UUID NOT NULL REFERENCES showtimes(id) ON DELETE RESTRICT,
    event_id                  UUID NOT NULL REFERENCES events(id) ON DELETE RESTRICT,
    original_face_value_minor BIGINT NOT NULL CHECK (original_face_value_minor >= 0),
    asking_price_minor        BIGINT NOT NULL CHECK (asking_price_minor >= 10000),
    platform_fee_minor        BIGINT NOT NULL CHECK (platform_fee_minor >= 0),
    buyer_total_minor         BIGINT NOT NULL CHECK (buyer_total_minor >= 0),
    currency                  VARCHAR(8) NOT NULL DEFAULT 'INR',
    status                    VARCHAR(24) NOT NULL CHECK (status IN ('ACTIVE', 'SOLD', 'CANCELLED')),
    buyer_user_id             UUID REFERENCES users(id) ON DELETE SET NULL,
    sold_at                   TIMESTAMPTZ,
    created_at                TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_resale_listings_active ON resale_listings(status, event_id, created_at DESC);

ALTER TABLE notification_outbox
    ADD COLUMN IF NOT EXISTS recipient_email VARCHAR(255),
    ADD COLUMN IF NOT EXISTS subject         VARCHAR(255),
    ADD COLUMN IF NOT EXISTS max_attempts    INT NOT NULL DEFAULT 5,
    ADD COLUMN IF NOT EXISTS last_error      TEXT,
    ADD COLUMN IF NOT EXISTS sent_at         TIMESTAMPTZ;
