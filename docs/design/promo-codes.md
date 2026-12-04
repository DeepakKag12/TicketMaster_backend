# Design: Promo Codes (`DiscountStrategy` & Validation)

## 1. Schema (`V3__pricing_fees_promos.sql`)
- `promo_codes`:
  - `id UUID PK`
  - `code VARCHAR(64) UNIQUE NOT NULL` (stored uppercase trimmed)
  - `description VARCHAR(255) NOT NULL`
  - `discount_type VARCHAR(16) NOT NULL` (`PERCENT` | `FLAT`)
  - `discount_value BIGINT NOT NULL` (`bps` e.g. `1000` = 10% for `PERCENT`, or minor units e.g. `50000` = ₹500 for `FLAT`)
  - `max_discount_minor BIGINT` (nullable cap for `PERCENT`)
  - `min_order_minor BIGINT NOT NULL DEFAULT 0`
  - `event_id UUID REFERENCES events(id)` (nullable = site-wide)
  - `max_total_uses INT` (nullable = unlimited)
  - `used_count INT NOT NULL DEFAULT 0`
  - `max_uses_per_user INT NOT NULL DEFAULT 1`
  - `valid_from TIMESTAMPTZ NOT NULL`
  - `valid_until TIMESTAMPTZ NOT NULL`
  - `active BOOLEAN NOT NULL DEFAULT TRUE`
- `promo_redemptions`:
  - `id UUID PK`, `promo_code_id UUID NOT NULL REFERENCES promo_codes(id)`, `user_id UUID NOT NULL REFERENCES users(id)`, `order_id UUID` (nullable until Phase 4 orders), `discount_minor BIGINT NOT NULL`, `redeemed_at TIMESTAMPTZ NOT NULL`

## 2. Strategy & Validation Flow
- `DiscountStrategy` interface (`boolean supports(PromoDiscountType)`, `long computeDiscountMinor(PromoCode, long adjustedSubtotalMinor)`):
  - `PercentageDiscountStrategy`: `(adjustedSubtotalMinor * discountValueBps) / 10_000` capped by `maxDiscountMinor` and `adjustedSubtotalMinor`.
  - `FlatAmountDiscountStrategy`: `Math.min(discountValueMinor, adjustedSubtotalMinor)`.
- `PromoValidationService` checks in order:
  1. Code exists & `active == true` (else `PROMO_INVALID`: "Promo code not found or inactive.")
  2. `now` between `valid_from` and `valid_until` (else `PROMO_EXPIRED`: "This promo code has expired or is not active yet.")
  3. `event_id == null || event_id.equals(showtimeEventId)` (else `PROMO_NOT_APPLICABLE`: "This promo code does not apply to this event.")
  4. `max_total_uses == null || used_count < max_total_uses` (else `PROMO_EXHAUSTED`: "This promo code has reached its redemption limit.")
  5. User redemptions `< max_uses_per_user` (else `PROMO_USER_LIMIT_REACHED`: "You have already used this promo code.")
  6. `adjustedSubtotalMinor >= min_order_minor` (else `PROMO_MIN_ORDER_NOT_MET`: "Minimum order of ₹X required for this code.")
- **Endpoints:**
  - `POST /api/v1/pricing/quote`: returns full `PriceQuote` (including `promoApplied`, `discountMinor`, and any `promoError` or throws 400/422 if `strictPromo=true`).
  - `POST /api/v1/holds/{holdToken}/promo` and `DELETE /api/v1/holds/{holdToken}/promo`: applies or removes a promo code on an active hold, updating `discount_minor`, `tax_minor`, `total_minor` atomically and returning the updated `HoldResponse` with `priceQuote`.
- **Seeded Codes (idempotent in `CatalogSeeder`):**
  1. `WELCOME10` — 10% off up to ₹500 (`minOrder ₹1,000`)
  2. `EARLYBIRD` — Flat ₹300 off (`minOrder ₹1,500`)
  3. `SHOWPASS500` — Flat ₹500 off (`minOrder ₹3,000`)
  4. `EXPIRED20` — Expired test promo (for validation testing)
