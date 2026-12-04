# Reverse Engineering: Verified Ticket Transfer

## 1. Publicly Observed Behavior (Verified)
- **Recipient Invite:** An owner selects an `ACTIVE` ticket and sends a transfer invite to a recipient's email address.
- **Pending State & Expiry:** Until accepted, the sender can cancel the transfer; the ticket cannot be scanned or resold while a transfer is pending, and unused invites expire cleanly.
- **Ownership Handoff:** When the recipient signs in and accepts, the old ticket/secret is invalidated (or rotated) and ownership moves to the recipient's account (`My Tickets`).

## 2. Inferred Architecture & Assumptions (Assumed)
- **`ticket_transfers` Table + Single-Use Token:** Stores `(ticket_id, from_user_id, to_email, transfer_token, status [PENDING|ACCEPTED|CANCELLED|EXPIRED], expires_at)`.
- **Secret Rotation on Accept:** Upon acceptance, `tickets.owner_user_id` updates to `recipientUserId`, `tickets.qr_secret` is rotated so the sender's old rotating QR immediately stops working, and `notification_outbox` notifies both parties.
