# Complete Planned Database Schema (Phases 1–5)

All monetary columns store integer minor units (`BIGINT`, paise) paired with `currency`. All timestamps are `TIMESTAMPTZ` in UTC.

```mermaid
erDiagram
    CITIES ||--o{ USERS : "saved_city"
    CITIES ||--o{ VENUES : "located_in"
    USERS ||--o{ REFRESH_TOKENS : "owns"
    USERS ||--o{ PASSWORD_RESET_TOKENS : "requests"
    USERS ||--o{ OAUTH_ACCOUNTS : "links"
    USERS ||--o{ EVENTS : "organizes"
    USERS ||--o{ FAVORITES : "saves"
    USERS ||--o{ AUDIT_LOGS : "triggers"

    VENUES ||--o{ VENUE_SECTIONS : "contains"
    VENUE_SECTIONS ||--o{ SEATS : "contains"

    EVENTS ||--o{ EVENT_ATTRACTIONS : "features"
    ATTRACTIONS ||--o{ EVENT_ATTRACTIONS : "appears_in"
    EVENTS ||--o{ SHOWTIMES : "scheduled_as"
    VENUES ||--o{ SHOWTIMES : "hosts"
    SHOWTIMES ||--o{ SHOW_SEATS : "materializes"
    SHOWTIMES ||--o{ SHOWTIME_GA_INVENTORY : "allocates_ga"
    VENUE_SECTIONS ||--o{ SHOWTIME_GA_INVENTORY : "has_ga_pool"
    SEATS ||--o{ SHOW_SEATS : "instantiated_as"

    SHOWTIMES ||--o{ WAITING_ROOM_ENTRIES : "queues"
    USERS ||--o{ WAITING_ROOM_ENTRIES : "waits_in"

    EVENTS ||--o{ PROMO_CODES : "offers"
    SHOWTIMES ||--o{ SEAT_HOLDS : "locks"
    USERS ||--o{ SEAT_HOLDS : "holds"
    SEAT_HOLDS ||--o{ HOLD_ITEMS : "reserves"
    SHOW_SEATS ||--o{ HOLD_ITEMS : "temporarily_locked_by"
    VENUE_SECTIONS ||--o{ HOLD_ITEMS : "ga_reserved_in"

    REALTIME_OUTBOX {
        uuid id PK
        uuid showtime_id
        bigint show_version
        string event_type
        jsonb payload
        string status
        timestamptz created_at
        timestamptz published_at
    }

    NOTIFICATION_OUTBOX {
        uuid id PK
        uuid user_id
        string event_type
        jsonb payload
        string status
        int attempts
        timestamptz next_attempt_at
        timestamptz created_at
    }

    USERS ||--o{ ORDERS : "places"
    SHOWTIMES ||--o{ ORDERS : "for_showtime"
    ORDERS ||--o{ ORDER_ITEMS : "contains"
    SHOW_SEATS ||--o| ORDER_ITEMS : "purchased_via"
    ORDERS ||--o{ PAYMENTS : "paid_by"

    ORDERS ||--o{ TICKETS : "issues"
    SHOW_SEATS ||--o| TICKETS : "grants_entry"
    TICKETS ||--o{ TICKET_TRANSFERS : "transferred_via"
    TICKETS ||--o{ RESALE_LISTINGS : "listed_on"

    OUTBOX_EVENTS {
        uuid id PK
        string aggregate_type
        uuid aggregate_id
        string event_type
        jsonb payload
        string status
        timestamptz created_at
    }

    IDEMPOTENCY_RECORDS {
        string idempotency_key PK
        uuid user_id
        string request_hash
        int response_status
        jsonb response_body
        timestamptz created_at
    }

    FEE_SCHEDULES {
        uuid id PK
        uuid event_id FK
        string code
        string label
        string fee_type
        bigint rate_value
        boolean active
    }

    PROMO_CODES {
        uuid id PK
        string code UK
        string discount_type
        bigint discount_value
        bigint max_discount_minor
        bigint min_order_minor
        uuid event_id FK
        int max_total_uses
        int used_count
        int max_uses_per_user
        timestamptz valid_from
        timestamptz valid_until
        boolean active
    }

    PROMO_REDEMPTIONS {
        uuid id PK
        uuid promo_code_id FK
        uuid user_id FK
        uuid order_id
        bigint discount_minor
        timestamptz redeemed_at
    }

    PAYMENT_WEBHOOK_EVENTS {
        uuid id PK
        string provider_event_id UK
        string event_type
        timestamptz processed_at
    }

    PAYMENTS {
        uuid id PK
        uuid order_id FK
        string provider
        string provider_intent_id UK
        bigint amount_minor
        bigint refunded_amount_minor
        string status
    }

    ORGANIZER_PROFILES {
        uuid user_id PK
        string display_name
        string support_email
        string gstin
        string verification_status
    }

    PRESALE_STAGES {
        uuid id PK
        uuid event_id FK
        string name
        string stage_type
        timestamptz starts_at
        timestamptz ends_at
        int ticket_limit_override
    }

    PRESALE_CODES {
        uuid id PK
        uuid stage_id FK
        string code UK
        int max_uses
        int uses_count
        int per_user_limit
    }

    PRESALE_REDEMPTIONS {
        uuid id PK
        uuid code_id FK
        uuid user_id FK
        string hold_token
        int tickets_count
    }

    EVENT_STAFF {
        uuid id PK
        uuid event_id FK
        uuid user_id FK
        string staff_role
        uuid assigned_by FK
    }

    CHECK_IN_LOGS {
        uuid id PK
        uuid event_id FK
        uuid showtime_id FK
        uuid ticket_id FK
        uuid scanned_by FK
        string result_status
        string client_scan_id UK
        timestamptz scanned_at
    }
```
