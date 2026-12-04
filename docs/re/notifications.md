# Reverse Engineering: Transactional Notifications

## 1. Publicly Observed Behavior (Verified)
- **Event-Driven Emails:** Fans receive order confirmation (with ticket summary), event postponed/rescheduled/cancelled notices, refund confirmation, and ticket transfer invites/acceptances.
- **Non-Blocking Checkout:** Checkout confirmation succeeds immediately even if SMTP/email delivery takes a few seconds asynchronously.

## 2. Inferred Architecture & Assumptions (Assumed)
- **Transactional Outbox (`notification_outbox`):** Writing the notification intent into `notification_outbox` inside the same PostgreSQL transaction as order confirmation/refund guarantees zero lost emails on crash.
- **JobRunr Worker + Retries + Dead-Lettering:** A background worker claims `PENDING` rows, renders Thymeleaf HTML templates, sends via `JavaMailSender` (Mailpit in Docker, console/mock in unit tests), and retries with exponential backoff up to `max_attempts`, transitioning exhausted rows to `DEAD_LETTER` rather than dropping them silently.
