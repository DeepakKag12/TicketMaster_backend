# Design: Notification Outbox, Thymeleaf & Dead-Letter Handling

## 1. Transactional Outbox & Worker
- Uses `notification_outbox` (`id`, `user_id`, `recipient_email`, `template_name`, `subject`, `payload JSONB`, `status [PENDING|SENT|DEAD_LETTER]`, `attempts`, `max_attempts`, `next_attempt_at`, `last_error`, `sent_at`, `created_at`).
- `NotificationOutboxDispatcher` (JobRunr recurring job every 5s + `@ConditionalOnProperty` scheduler guard):
  - Claims due `PENDING` rows (`next_attempt_at <= NOW()`) with `FOR UPDATE SKIP LOCKED`.
  - Renders HTML via Spring `TemplateEngine` (`templates/email/{order-confirmed,event-cancelled,refund-issued,ticket-transfer}.html`).
  - Sends via `EmailSender` (`SmtpEmailSender` using `JavaMailSender` when enabled, `ConsoleEmailSender` fallback in test/no-SMTP).
  - On exception: increments `attempts`; if `attempts >= max_attempts` -> sets `status = 'DEAD_LETTER'`; else schedules exponential backoff (`2^attempts * 15s`).

## 2. Testing
- Integration/unit test verifies retry backoff and transition to `DEAD_LETTER` when `EmailSender` fails `max_attempts` times.
