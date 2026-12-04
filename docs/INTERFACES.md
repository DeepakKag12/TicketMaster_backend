# Ports & Interfaces

Every domain/application port is small and focused (Interface Segregation Principle), defined in `com.showpass.domain.port` (or application policy ports), and implemented via Spring-configured adapters in `com.showpass.infrastructure`.

## Implemented in Phase 1 (Checkpoints 1A & 1B)
| Port | Package | Responsibility | Active Implementation(s) |
| :--- | :--- | :--- | :--- |
| `Clock` | `com.showpass.domain.port` | UTC current time abstraction | `ClockConfig` (`Instant::now`) |
| `DependencyProbe` | `com.showpass.domain.port` | Health check for infra dependencies | `PostgresReadinessProbe`, `RedisReadinessProbe` |
| `Authorizer` | `com.showpass.domain.port` | Caller principal, RBAC, and ownership checks | `SpringSecurityAuthorizer` |
| `AuthStrategy` | `com.showpass.domain.port` | Pluggable login strategies | `PasswordAuthStrategy`, `GoogleOAuthStrategy` |
| `PasswordHasher` | `com.showpass.domain.port` | Password hashing & verification | `Argon2PasswordHasher` |
| `TokenSigner` | `com.showpass.domain.port` | JWT access token signing & parsing | `NimbusJwtTokenSigner` |
| `TokenRevocationStore` | `com.showpass.domain.port` | Access JTI & watermark revocation | `RedisTokenRevocationStore` |
| `RateLimiter` | `com.showpass.domain.port` | Distributed sliding/window rate limiter | `RedisRateLimiter` |
| `NotificationSender` | `com.showpass.domain.port` | Email dispatch abstraction | `ConsoleNotificationSender`, `SmtpNotificationSender` |
| `AuditLogger` | `com.showpass.domain.port` | Append-only audit trail | `JpaAuditLogger` |
| `AuthUserStore` | `com.showpass.domain.port` | User & profile persistence port | `JpaUserStoreAdapter` |
| `RefreshTokenStore` | `com.showpass.domain.port` | Rotating refresh token family persistence | `JpaRefreshTokenStoreAdapter` |
| `AuthTokenStore` | `com.showpass.domain.port` | Password reset & OAuth account persistence | `JpaAuthTokenStoreAdapter` |
| `CatalogReadPort` | `com.showpass.domain.port` | Read-only catalog & detail page queries | `JdbcCatalogReadAdapter` |
| `SearchEngine` | `com.showpass.domain.port` | Full-text + trigram typo-tolerant search | `PostgresFtsSearchEngine` |
| `FeedSectionProvider` | `com.showpass.domain.port` | Ordered home feed shelf strategies | `RecommendedFeedProvider`, `TrendingFeedProvider`, `ThisWeekendFeedProvider`, category beans |
| `FavoriteStore` | `com.showpass.domain.port` | Polymorphic event/artist/venue favorites | `JdbcFavoriteStoreAdapter` |

## Implemented in Phase 2
| Port | Package | Responsibility | Active Implementation(s) |
| :--- | :--- | :--- | :--- |
| `SeatMapReadPort` | `com.showpass.domain.port` | Read showtime seat map & compact versioned snapshot | `JdbcSeatMapReadAdapter` |
| `SeatLockManager` | `com.showpass.domain.port` | Layer-1 atomic all-or-nothing Redis batch seat lock | `RedisSeatLockManager` (fails open to Postgres) |
| `SeatInventory` | `com.showpass.domain.port` | Authoritative Postgres CAS, `SKIP LOCKED`, GA counters & version | `PostgresSeatInventoryAdapter` |
| `SeatSelectionStrategy` | `com.showpass.domain.port` | Pluggable seat acquisition strategies (OCP factory) | `ManualSelectionStrategy`, `BestAvailableStrategy`, `GeneralAdmissionStrategy` |
| `SeatHoldStore` | `com.showpass.domain.port` | `seat_holds` & `hold_items` lifecycle persistence | `JdbcSeatHoldStoreAdapter` |
| `IdempotencyStore` | `com.showpass.domain.port` | `Idempotency-Key` request hash & response cache | `JdbcIdempotencyStoreAdapter` |
| `RealtimeOutboxWriter` | `com.showpass.domain.port` | Transactional `realtime_outbox` append on seat change | `JdbcRealtimeOutboxAdapter` |
| `RealtimePublisher` | `com.showpass.domain.port` | Cross-instance Redis Pub/Sub -> STOMP delta relay | `RedisRealtimePublisher` |

## Planned Ports Across Phases 3–5
| Port | Phase | Responsibility | Planned Implementation(s) |
| :--- | :--- | :--- | :--- |
| `QueueStore` | Phase 3 | Waiting room queue ZSET & admission tokens | `RedisQueueStore` |
| `PricingStrategy` | Phase 3 | Base vs surge/dynamic ticket pricing | `FixedPricingStrategy`, `DemandTierPricingStrategy` |
| `FeeCalculator` | Phase 3 | Service fee, facility charge, GST math | `IndianGstFeeCalculator` |
| `PaymentGateway` | Phase 4 | Intent creation, capture, webhook verify | `MockPaymentGateway`, `StripePaymentGateway` |
| `TicketIssuer` | Phase 4 | Issue digital ticket rows & PDF passes | `ShowPassTicketIssuer` |
| `TicketQrSigner` | Phase 4 | Rotating HMAC QR payload sign/verify | `HmacTotpQrSigner` |
| `RefundPolicy` | Phase 4 | Refund eligibility & fee rules | `StandardRefundPolicy` |
| `ImageStorage` | Phase 5 | Event poster & banner storage | `LocalImageStorage`, `CloudinaryImageStorage` |
| `AuditLogger` | Phase 1B / 5 | Append-only security & admin audit trail | `PostgresAuditLogger` |
