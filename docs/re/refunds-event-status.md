# Reverse Engineering: Refunds & Event Status Changes

## 1. Publicly Observed Behavior (Verified)
- **Cancelled Events:** Fans receive an automatic full refund (including ticket price + service/facility fees) without needing to submit a manual request.
- **Postponed / Rescheduled Events:** Tickets remain valid for the new date, and fans are offered a time-limited self-service refund window if they cannot attend.
- **Fan-Initiated Cancellation:** Voluntary fan refunds follow the organizer's policy window (e.g., allowed up to 48 hours before showtime with processing fee retained, or non-refundable within 48 hours).

## 2. Inferred Architecture & Assumptions (Assumed)
- **`RefundPolicy` Port (`StandardRefundPolicy`):** Evaluates `(Order, EventStatus, ShowtimeStart, now)` -> `(eligible, fullRefundIncludingFees, refundAmountMinor, reason)`.
- **Bulk Event Cancellation Job (JobRunr):** When an organizer/admin transitions an event to `CANCELLED`, a JobRunr background job chunks through all `CONFIRMED` orders, issues gateway refunds, marks tickets `REFUNDED`, releases seats/GA capacity, and enqueues refund emails in `notification_outbox`.
