# Reverse Engineering: Pricing, Dynamic Tiers & Itemized Fees

## 1. Publicly Observed Behavior (Verified)
- **Price Levels / Tiers:** Events define distinct price levels per section or GA zone (e.g., VIP, Gold, Silver, GA), displayed upfront on the event page and seat map.
- **Dynamic / Demand-Based Pricing:** Public Ticketmaster disclosures explain that ticket prices can adjust dynamically based on remaining inventory or demand ("Platinum" / market-priced tickets) before a fan locks seats.
- **All-In / Itemized Fee Breakdown:** Before payment, fans see an itemized breakdown:
  - Ticket face value (`basePrice × quantity`)
  - Service / Convenience fee (percentage +/or per-ticket flat fee)
  - Venue / Facility charge (per-ticket)
  - Order processing fee (flat per-order, waived or adjusted per policy)
  - Taxes (e.g., 18% GST on service fee / applicable entertainment tax)
- **Price Stability During Hold:** Once seats are held, the quoted price is locked for the hold duration so the price does not jump mid-checkout.

## 2. Inferred Architecture & Assumptions (Assumed)
- **Strategy / Decorator Chain (`PricingStrategy`):** Base section price can be passed through composable pricing rules (e.g., `BasePriceStrategy` -> `DemandSurgePricingStrategy` when remaining availability drops below a threshold, capped at a configured multiplier, or `EarlyBirdDiscountStrategy` before a cutoff).
- **Composable `FeeCalculator`:** Fee rules (service fee %, facility fee, processing fee, GST) should live in DB-backed `fee_schedules` (per event or global default) with integer paise/minor-unit `Money` arithmetic (`HALF_UP` rounding) to avoid floating-point drift.
- **Quote Persistence on Hold/Order:** Computing and snapshotting a deterministic `PriceQuote` (`subtotal`, `fees[]`, `discount`, `tax`, `grandTotal`) whenever seats are held or promo codes are applied guarantees checkout totals match the seat-tray preview to the exact rupee/paise.
