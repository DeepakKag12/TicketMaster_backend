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

## Implemented in Phase 3
| Port | Package | Responsibility | Active Implementation(s) |
| :--- | :--- | :--- | :--- |
| `QueueStore` | `com.showpass.domain.port` | Redis ZSET waiting room queue & admission TTL keys | `RedisQueueStore` |
| `AdmissionPolicy` | `com.showpass.domain.port` | Batch size computation per admission interval | `FixedBatchAdmissionPolicy` |
| `QueueTokenSigner` | `com.showpass.domain.port` | HMAC-SHA256 signed queue admission tokens | `HmacQueueTokenSigner` |
| `QueueRealtimePublisher` | `com.showpass.domain.port` | STOMP queue batch & user admission notifications | `RedisQueueRealtimePublisher` |
| `RateLimiter` | `com.showpass.domain.port` | Atomic Redis fixed/sliding-window throttling | `RedisRateLimiter` |
| `PricingStrategy` | `com.showpass.domain.port` | Composable ticket pricing (base + demand surge) | `BaseTierPricingStrategy`, `DemandSurgePricingStrategy` |
| `FeeSchedulePort` | `com.showpass.domain.port` | DB-backed event/global fee schedule lookup | `JdbcFeeScheduleAdapter` |
| `PromoCodePort` | `com.showpass.domain.port` | Promo code lookup & user redemption counts | `JdbcPromoCodeAdapter` |
| `DiscountStrategy` | `com.showpass.domain.port` | Percentage (capped) & flat promo discount calculation | `PercentageDiscountStrategy`, `FlatAmountDiscountStrategy` |

## Implemented in Phase 4
| Port | Package | Responsibility | Active Implementation(s) |
| :--- | :--- | :--- | :--- |
| `OrderStore` | `com.showpass.domain.port` | Order, order item, and payment persistence | `JdbcOrderStoreAdapter` |
| `PaymentGateway` | `com.showpass.domain.port` | Intent creation, confirmation, refund, webhook verification | `MockPaymentGateway`, `StripePaymentGateway` |
| `NotificationOutboxPort` | `com.showpass.domain.port` | Transactional notification outbox append, claim, retry/DLQ | `JdbcNotificationOutboxAdapter` |
| `EmailSender` | `com.showpass.domain.port` | HTML email delivery | `SmtpEmailSender`, `ConsoleEmailSender` |
| `TicketStore` | `com.showpass.domain.port` | Digital ticket issuance, ownership, transfer & resale updates | `JdbcTicketStoreAdapter` |
| `TicketQrSigner` | `com.showpass.domain.port` | 15s rotating HMAC-SHA256 QR payload sign/verify | `HmacTotpQrSigner` |
| `TicketRenderer` | `com.showpass.domain.port` | OpenPDF downloadable pass generator | `OpenPdfTicketRenderer` |
| `RefundPolicy` | `com.showpass.domain.port` | Event status & cutoff-based refund eligibility calculator | `StandardRefundPolicy` |

## Phase 5 Ports (Organizer, Presale, Gate Scanner & Audit)
| Port | Package | Responsibility | Implementation(s) |
| :--- | :--- | :--- | :--- |
| `ImageStorage` | `com.showpass.domain.port` | Event poster & banner storage | `LocalImageStorageAdapter` |
| `OrganizerStore` | `com.showpass.domain.port` | Organizer profiles, venues, events, showtimes, analytics, CSV export | `JdbcOrganizerStoreAdapter` |
| `PresaleStore` | `com.showpass.domain.port` | Presale stages, codes, redemptions, and on-sale status queries | `JdbcPresaleStoreAdapter` |
| `GateStore` | `com.showpass.domain.port` | Event staff assignments, atomic ticket check-in, offline manifest & sync | `JdbcGateStoreAdapter` |
| `AdminStore` | `com.showpass.domain.port` | Organizer moderation, event suspension, platform stats & audit log queries | `JdbcAdminStoreAdapter` |
| `AuditLogger` | `com.showpass.domain.port` | Append-only security & admin audit trail | `JpaAuditLogger` |
