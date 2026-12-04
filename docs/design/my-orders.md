# Design: My Orders & My Tickets Wallet

## 1. Read Projections & Endpoints
- `GET /api/v1/orders`: returns caller's orders sorted newest first with `orderNumber`, `status`, `grandTotalMinorUnits`, `eventTitle`, `venueName`, `showtimeStart`, `itemCount`.
- `GET /api/v1/orders/{orderId}`: owner/admin-scoped order receipt with `items`, `paymentStatus`, `refundedAmountMinorUnits`, and issued `tickets`.
- `POST /api/v1/orders/{orderId}/refund`: fan self-service refund request evaluated by `RefundPolicy`.
- `GET /api/v1/tickets`: returns caller's owned tickets (`owner_user_id = currentUserId`) split/filterable by `upcoming` vs `past`, including `ticketCode`, `status`, `sectionName`, `rowLabel`, `seatNumber`, `eventTitle`, `eventStatus`, `showtimeStart`, `venueName`, `pendingTransferId`, `activeResaleListingId`.
- `GET /api/v1/tickets/{ticketId}/qr`: owner-only rotating QR payload (`15s` window).
- `GET /api/v1/tickets/{ticketId}/pdf`: owner-only `application/pdf` pass download.
