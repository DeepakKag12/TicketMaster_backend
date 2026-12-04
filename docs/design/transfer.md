# Design: Verified Ticket Transfer

## 1. Schema & Endpoints
- `ticket_transfers`: `(id, ticket_id, from_user_id, to_email, transfer_token UNIQUE, status [PENDING|ACCEPTED|CANCELLED|EXPIRED], expires_at, accepted_by_user_id, created_at, updated_at)`.
- `POST /api/v1/tickets/{ticketId}/transfer`: validates `ticket.ownerUserId == currentUserId` and `ticket.status == ACTIVE`, sets `tickets.status = TRANSFER_PENDING` (or keeps `ACTIVE` with active-transfer lock), creates 48h `ticket_transfers` row, enqueues `ticket-transfer` email.
- `POST /api/v1/transfers/{token}/accept`: requires authenticated user (recipient), verifies `status == PENDING && expires_at > now`, rotates `tickets.qr_secret`, updates `tickets.owner_user_id = currentUserId` and `tickets.status = ACTIVE`, marks transfer `ACCEPTED`.
- `DELETE /api/v1/transfers/{transferId}`: sender cancels pending transfer -> restores ticket to `ACTIVE`.
