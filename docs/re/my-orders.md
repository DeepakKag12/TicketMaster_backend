# Reverse Engineering: My Orders & My Tickets Wallet

## 1. Publicly Observed Behavior (Verified)
- **Upcoming vs Past Tabs:** Fans view active upcoming tickets first (with live QR access, transfer, resale, and PDF download actions), separated from past/cancelled/refunded history.
- **Order Receipt Detail:** Each order displays itemized totals, payment status, refund status, and individual ticket cards.

## 2. Inferred Architecture & Assumptions (Assumed)
- **Owner-Scoped Queries:** `GET /api/v1/orders` and `GET /api/v1/tickets` filter strictly by `currentUserId` (with `owner_user_id` on `tickets` so transferred/resold tickets appear in the new owner's wallet immediately).
