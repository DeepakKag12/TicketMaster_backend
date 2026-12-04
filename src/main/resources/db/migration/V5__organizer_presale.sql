-- Phase 5: Organizer Studio, Presale & On-Sale Stages, Gate Scanner, and RBAC/Audit extensions

ALTER TABLE users DROP CONSTRAINT IF EXISTS chk_users_role;
ALTER TABLE users ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ORGANIZER', 'SCANNER', 'ADMIN'));

ALTER TABLE events ADD COLUMN IF NOT EXISTS moderation_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE'
    CHECK (moderation_status IN ('ACTIVE', 'SUSPENDED'));

ALTER TABLE tickets ADD COLUMN IF NOT EXISTS checked_in_by UUID REFERENCES users(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_tickets_showtime_status ON tickets (showtime_id, status);

CREATE TABLE organizer_profiles (
    user_id             UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    display_name        VARCHAR(160) NOT NULL,
    support_email       VARCHAR(255) NOT NULL,
    gstin               VARCHAR(32),
    verification_status VARCHAR(24) NOT NULL DEFAULT 'PENDING'
        CHECK (verification_status IN ('PENDING', 'APPROVED', 'SUSPENDED')),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE presale_stages (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id              UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    name                  VARCHAR(120) NOT NULL,
    stage_type            VARCHAR(24) NOT NULL CHECK (stage_type IN ('CODE', 'ELIGIBILITY', 'GENERAL')),
    starts_at             TIMESTAMPTZ NOT NULL,
    ends_at               TIMESTAMPTZ NOT NULL,
    ticket_limit_override INT CHECK (ticket_limit_override IS NULL OR ticket_limit_override >= 1),
    sort_order            INT NOT NULL DEFAULT 1,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (ends_at > starts_at)
);

CREATE INDEX idx_presale_stages_event ON presale_stages (event_id, starts_at, ends_at);

CREATE TABLE presale_codes (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    stage_id       UUID NOT NULL REFERENCES presale_stages(id) ON DELETE CASCADE,
    code           VARCHAR(64) NOT NULL,
    max_uses       INT NOT NULL DEFAULT 100 CHECK (max_uses >= 1),
    uses_count     INT NOT NULL DEFAULT 0 CHECK (uses_count >= 0),
    per_user_limit INT NOT NULL DEFAULT 1 CHECK (per_user_limit >= 1),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX ux_presale_codes_upper ON presale_codes (UPPER(code));
CREATE INDEX idx_presale_codes_stage ON presale_codes (stage_id);

CREATE TABLE presale_redemptions (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code_id       UUID NOT NULL REFERENCES presale_codes(id) ON DELETE CASCADE,
    user_id       UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    hold_token    VARCHAR(128) NOT NULL,
    tickets_count INT NOT NULL DEFAULT 1 CHECK (tickets_count >= 1),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_presale_redemptions_code_user ON presale_redemptions (code_id, user_id);

CREATE TABLE event_staff (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id    UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    staff_role  VARCHAR(24) NOT NULL DEFAULT 'SCANNER' CHECK (staff_role IN ('SCANNER', 'DOOR_MANAGER')),
    assigned_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ux_event_staff UNIQUE (event_id, user_id)
);

CREATE INDEX idx_event_staff_user ON event_staff (user_id);

CREATE TABLE check_in_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id        UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    showtime_id     UUID NOT NULL REFERENCES showtimes(id) ON DELETE CASCADE,
    ticket_id       UUID REFERENCES tickets(id) ON DELETE SET NULL,
    scanned_by      UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    result_status   VARCHAR(24) NOT NULL CHECK (result_status IN ('VALID', 'ALREADY_USED', 'INVALID', 'EXPIRED', 'CANCELLED', 'WRONG_SHOWTIME')),
    client_scan_id  VARCHAR(128),
    qr_code_snippet VARCHAR(64),
    scanned_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX ux_check_in_logs_client_scan ON check_in_logs (client_scan_id) WHERE client_scan_id IS NOT NULL;
CREATE INDEX idx_check_in_logs_showtime ON check_in_logs (showtime_id, scanned_at DESC);
