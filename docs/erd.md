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
    SEATS ||--o{ SHOW_SEATS : "instantiated_as"

    SHOWTIMES ||--o{ WAITING_ROOM_ENTRIES : "queues"
    USERS ||--o{ WAITING_ROOM_ENTRIES : "waits_in"

    EVENTS ||--o{ PROMO_CODES : "offers"
    SHOWTIMES ||--o{ SEAT_HOLDS : "locks"
    USERS ||--o{ SEAT_HOLDS : "holds"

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
```
