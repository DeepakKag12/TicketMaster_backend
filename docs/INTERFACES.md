# Ports & Interfaces

Every domain/application port is small and focused (Interface Segregation Principle), defined in `com.showpass.domain.port` (or application policy ports), and implemented via Spring-configured adapters in `com.showpass.infrastructure`.

## Implemented in Checkpoint 1A
| Port | Package | Responsibility | Active Implementation(s) |
| :--- | :--- | :--- | :--- |
| `Clock` | `com.showpass.domain.port` | UTC current time abstraction | `ClockConfig` (`Instant::now`) |
| `DependencyProbe` | `com.showpass.domain.port` | Health check for infra dependencies | `PostgresReadinessProbe`, `RedisReadinessProbe` |

## Planned Ports Across Phases 1–5
| Port | Phase | Responsibility | Planned Implementation(s) |
| :--- | :--- | :--- | :--- |
| `Authorizer` | Phase 1B / 5 | Ownership & RBAC policy checks | `SpringSecurityAuthorizer` |
| `AuthStrategy` | Phase 1B | Pluggable login strategies | `PasswordAuthStrategy`, `GoogleOAuthStrategy` |
| `PasswordHasher` | Phase 1B | Password hashing & verification | `Argon2PasswordHasher` (BouncyCastle) |
| `TokenSigner` | Phase 1B | JWT access token signing & parsing | `NimbusJwtTokenSigner` |
| `TokenRevocationStore` | Phase 1B | Access JTI & refresh family revocation | `RedisTokenRevocationStore` |
| `RateLimiter` | Phase 1B / 3 | Distributed sliding/bucket rate limiting | `RedisRateLimiter` |
| `NotificationSender` | Phase 1B / 4 | Email dispatch abstraction | `ConsoleNotificationSender`, `SmtpNotificationSender` |
| `SearchEngine` | Phase 1C | Full-text & typo-tolerant catalog search | `PostgresFtsSearchEngine` |
| `FeedSectionProvider` | Phase 1C | Extensible home feed shelf strategies | `RecommendedFeedProvider`, `TrendingFeedProvider`, `WeekendFeedProvider`, `CategoryFeedProvider` |
| `SeatLockManager` | Phase 2 | Fast-layer distributed hold tracking | `RedisSeatLockManager` (with PG source of truth) |
| `SeatInventory` | Phase 2 | Transactional DB seat/GA state transitions | `PostgresSeatInventoryAdapter` |
| `RealtimePublisher` | Phase 2 | Broadcast seat & queue updates | `RedisStompRealtimePublisher` |
| `QueueStore` | Phase 3 | Waiting room queue ZSET & admission tokens | `RedisQueueStore` |
| `PricingStrategy` | Phase 3 | Base vs surge/dynamic ticket pricing | `FixedPricingStrategy`, `DemandTierPricingStrategy` |
| `FeeCalculator` | Phase 3 | Service fee, facility charge, GST math | `IndianGstFeeCalculator` |
| `PaymentGateway` | Phase 4 | Intent creation, capture, webhook verify | `MockPaymentGateway`, `StripePaymentGateway` |
| `TicketIssuer` | Phase 4 | Issue digital ticket rows & PDF passes | `ShowPassTicketIssuer` |
| `TicketQrSigner` | Phase 4 | Rotating HMAC QR payload sign/verify | `HmacTotpQrSigner` |
| `RefundPolicy` | Phase 4 | Refund eligibility & fee rules | `StandardRefundPolicy` |
| `ImageStorage` | Phase 5 | Event poster & banner storage | `LocalImageStorage`, `CloudinaryImageStorage` |
| `AuditLogger` | Phase 1B / 5 | Append-only security & admin audit trail | `PostgresAuditLogger` |
