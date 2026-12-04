-- Phase 3: Fee Schedules, Promo Codes, Redemptions, and Hold Quote Snapshots

CREATE TABLE fee_schedules (
    id          UUID PRIMARY KEY,
    event_id    UUID REFERENCES events(id) ON DELETE CASCADE,
    code        VARCHAR(64) NOT NULL,
    label       VARCHAR(128) NOT NULL,
    fee_type    VARCHAR(32) NOT NULL CHECK (fee_type IN ('PERCENTAGE_SUBTOTAL', 'FLAT_PER_TICKET', 'FLAT_PER_ORDER', 'TAX_PERCENTAGE')),
    rate_value  BIGINT NOT NULL CHECK (rate_value >= 0),
    sort_order  INT NOT NULL DEFAULT 0,
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_fee_schedules_event_active ON fee_schedules(event_id, active, sort_order);

-- Seed default global Indian ticketing fee schedule (amounts in minor units / bps)
INSERT INTO fee_schedules (id, event_id, code, label, fee_type, rate_value, sort_order, active)
VALUES
    ('10000000-0000-0000-0000-000000000001', NULL, 'CONVENIENCE_FEE', 'Convenience Fee (10%)', 'PERCENTAGE_SUBTOTAL', 1000, 10, TRUE),
    ('10000000-0000-0000-0000-000000000002', NULL, 'FACILITY_FEE', 'Venue Facility Charge', 'FLAT_PER_TICKET', 4000, 20, TRUE),
    ('10000000-0000-0000-0000-000000000003', NULL, 'PROCESSING_FEE', 'Order Processing Fee', 'FLAT_PER_ORDER', 2500, 30, TRUE),
    ('10000000-0000-0000-0000-000000000004', NULL, 'GST', 'GST (18% on Fees)', 'TAX_PERCENTAGE', 1800, 40, TRUE)
ON CONFLICT DO NOTHING;

CREATE TABLE promo_codes (
    id                 UUID PRIMARY KEY,
    code               VARCHAR(64) NOT NULL UNIQUE,
    description        VARCHAR(255) NOT NULL,
    discount_type      VARCHAR(16) NOT NULL CHECK (discount_type IN ('PERCENT', 'FLAT')),
    discount_value     BIGINT NOT NULL CHECK (discount_value > 0),
    max_discount_minor BIGINT CHECK (max_discount_minor IS NULL OR max_discount_minor > 0),
    min_order_minor    BIGINT NOT NULL DEFAULT 0 CHECK (min_order_minor >= 0),
    event_id           UUID REFERENCES events(id) ON DELETE CASCADE,
    max_total_uses     INT CHECK (max_total_uses IS NULL OR max_total_uses > 0),
    used_count         INT NOT NULL DEFAULT 0 CHECK (used_count >= 0),
    max_uses_per_user  INT NOT NULL DEFAULT 1 CHECK (max_uses_per_user > 0),
    valid_from         TIMESTAMPTZ NOT NULL,
    valid_until        TIMESTAMPTZ NOT NULL,
    active             BOOLEAN NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_promo_codes_code ON promo_codes(code);

CREATE TABLE promo_redemptions (
    id             UUID PRIMARY KEY,
    promo_code_id  UUID NOT NULL REFERENCES promo_codes(id) ON DELETE CASCADE,
    user_id        UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    order_id       UUID,
    discount_minor BIGINT NOT NULL CHECK (discount_minor >= 0),
    redeemed_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_promo_redemptions_code_user ON promo_redemptions(promo_code_id, user_id);

ALTER TABLE seat_holds
    ADD COLUMN IF NOT EXISTS device_fingerprint VARCHAR(128),
    ADD COLUMN IF NOT EXISTS dynamic_adjustment_minor BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS fees_minor BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS discount_minor BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS tax_minor BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS total_minor BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS promo_code VARCHAR(64);
