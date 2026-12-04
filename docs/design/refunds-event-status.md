# Design: Refunds & Event Status Handling

## 1. `RefundPolicy` (`StandardRefundPolicy`)
- `CANCELLED` event/showtime -> full refund (100% including fees & taxes).
- `POSTPONED` / `RESCHEDULED` -> full self-service refund eligible while event is in postponed/rescheduled refund window.
- `ON_SALE` fan-initiated cancellation -> eligible if `showtimeStart > now + 48h`, refunding `grandTotal - processingFee` (or full if processingFee = 0). Within 48h -> `422 REFUND_WINDOW_CLOSED`.

## 2. Bulk Event Cancellation & Refund Job
- `UpdateEventStatusUseCase` (ORGANIZER/ADMIN): updates `events.status` (and `showtimes.status`), enqueues `EventCancellationRefundJob` via JobRunr `BackgroundJob.enqueue(...)`.
- `EventCancellationRefundJob`: queries `CONFIRMED` orders for the event in batches, calls `RefundOrderUseCase.refundFullForCancellation(orderId)` (gateway refund -> `orders.status = REFUNDED` -> `tickets.status = REFUNDED` -> release `show_seats` / GA -> append `event-cancelled` + `refund-issued` emails to `notification_outbox`).
