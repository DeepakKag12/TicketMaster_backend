# Reverse Engineering: Capped Fan-to-Fan Resale Marketplace

## 1. Publicly Observed Behavior (Verified)
- **Face-Value / Capped Resale:** Fan-to-fan resale exchanges allow ticket holders who cannot attend to list `ACTIVE` tickets for sale at a regulated price cap (e.g., at or within 10% of original face value).
- **Atomic Purchase & Ownership Transfer:** A buyer purchases a listed ticket at the listed price + platform resale fee; the seller's ticket is invalidated and the buyer receives a fresh active ticket with a new QR secret.
- **Delist Before Sale:** Sellers can cancel a listing anytime before a buyer locks/purchases it.

## 2. Inferred Architecture & Assumptions (Assumed)
- **`resale_listings` Table + Atomic Purchase Lock:** `UPDATE resale_listings SET status = 'SOLD', buyer_user_id = :buyerId, sold_at = :now WHERE id = :id AND status = 'ACTIVE'` prevents two buyers from buying the same resale ticket concurrently.
- **Price Cap Validation:** Server enforces `askingPriceMinor <= originalFaceValueMinor * 1.10` (110% cap) on `POST /api/v1/resale/listings`, rejecting scalper markups with `422`.
