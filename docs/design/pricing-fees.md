# Design: Pricing Engine & Fee Calculator

## 1. Hexagonal Architecture & Ports
- **Domain Models (`com.showpass.domain.model.PricingModels`):**
  - `FeeType`: `PERCENTAGE_SUBTOTAL` | `FLAT_PER_TICKET` | `FLAT_PER_ORDER` | `TAX_PERCENTAGE`
  - `FeeRule`: `(code, label, feeType, rateBpsOrMinor, appliesTo)`
  - `PriceQuoteLine`: `(label, type, amountMinor)`
  - `PriceQuote`: `(currency, ticketCount, baseSubtotalMinor, dynamicAdjustmentMinor, adjustedSubtotalMinor, discountMinor, promoCode, feeLines, taxMinor, grandTotalMinor, surgeApplied, surgeMultiplier)`
- **Composable `PricingStrategy` Chain (`com.showpass.domain.port.PricingStrategy`):**
  - `BaseTierPricingStrategy`: sums section/GA base prices (`basePriceMinor` per seat or GA zone).
  - `DemandSurgePricingStrategy`: checks remaining availability ratio for the showtime; if `< 25%` remaining (or `is_high_demand` with `< 50%` remaining), applies a capped `1.15x` (`15%`) demand multiplier (rounded to nearest rupee / 100 minor units) and records `dynamicAdjustmentMinor` transparently.
- **Composable `FeeCalculator` (`com.showpass.application.service.pricing.FeeCalculator`):**
  - Reads active `fee_schedules` from `FeeSchedulePort` (event-specific override or `GLOBAL` default):
    1. Convenience / Service Fee (`10%` of adjusted ticket subtotal, i.e., `1000 bps`)
    2. Venue Facility Fee (`₹40` / `4000` minor per ticket)
    3. Order Processing Fee (`₹25` / `2500` minor flat per order)
    4. GST (`18%` / `1800 bps` on `(Service Fee + Processing Fee)`)
- **Integer Arithmetic (`Money` / `long` minor units):**
  - All calculations use `long` minor units (paise) and `BigDecimal` `HALF_UP` rounding only for `bps` multiplication, never `double`.
- **Hold Integration:**
  - `POST /api/v1/holds` computes and snapshots `subtotal_minor`, `fees_minor`, `discount_minor`, `tax_minor`, `total_minor`, `promo_code` on `seat_holds` (in `V3__pricing_fees_promos.sql`).
  - `POST /api/v1/pricing/quote` previews a live `PriceQuote` for any `(showtimeId, seatIds | gaZone, promoCode)` or active `holdToken` without mutating inventory.

## 2. SOLID Checklist
- **SRP:** `PricingStrategy` computes ticket pricing; `FeeCalculator` computes fees/taxes; `DiscountStrategy` computes promo deductions.
- **OCP:** New pricing tiers or fee rules are added via strategy beans or DB `fee_schedules` rows without changing `QuotePriceUseCase`.
- **DIP:** `QuotePriceUseCase` depends on `FeeSchedulePort`, `PromoCodePort`, and `PricingStrategy` interfaces.
