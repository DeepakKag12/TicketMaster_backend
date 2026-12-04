# Reverse Engineering: Promo & Offer Codes

## 1. Publicly Observed Behavior (Verified)
- **Code Entry Input:** Fans can enter a promo/offer code in the seat tray or checkout summary and click "Apply", seeing immediate feedback without losing their held seats.
- **Clear Validation Messages:** Invalid, expired, exhausted, below-minimum-spend, or non-applicable codes display specific inline messages (e.g., "Code expired", "Minimum order ₹2,000 required", "Usage limit reached").
- **Single Active Code & Discount Line:** Applying a valid code updates the itemized breakdown with a visible negative discount line (e.g., `-₹500`) and updates tax/total accordingly, with an option to remove/replace the code.
- **Scope & Limits:** Public promo rules commonly include percentage off (with optional max discount cap), flat amount off, validity window (`starts_at` / `ends_at`), total redemptions cap, per-user redemption cap, and optional event/category targeting.

## 2. Inferred Architecture & Assumptions (Assumed)
- **`DiscountStrategy` Interface:** Separating `PercentageDiscountStrategy`, `FlatAmountDiscountStrategy`, and `MaxCap` handling keeps calculation pure and unit-testable in integer minor units.
- **Normalized `promo_codes` + `promo_redemptions` Tables:** Storing uppercased normalized codes, `discount_type` (`PERCENT` | `FLAT`), `discount_value`, `max_discount_minor`, `min_order_minor`, `max_total_uses`, `max_uses_per_user`, `valid_from`, `valid_until`, and `event_id` (nullable for site-wide) handles all common promotional patterns.
- **Concurrency-Safe Redemption Reservation:** When an order confirms (Phase 4), incrementing `used_count` atomically (`WHERE max_total_uses IS NULL OR used_count < max_total_uses`) prevents race conditions on limited-use codes; during Phase 3 quote/hold preview, eligibility is validated read-only and previewed on the quote.
