# ShowPass — Implemented Features Matrix

| Domain | Feature | Status | Key Files |
| :--- | :--- | :---: | :--- |
| **Auth & RBAC** | Argon2id hashing, JWT + rotating refresh cookie, Google OAuth, password reset, `USER / ORGANIZER / SCANNER / ADMIN` | Complete | `AuthController`, `SecurityConfig`, `JwtAuthenticationFilter` |
| **Discovery** | 10 Indian cities, 16 venues, 72 events, FTS + `pg_trgm` typo search, Redis read-through cache, favorites | Complete | `CatalogSeeder`, `SearchController`, `FavoriteController` |
| **Seat Map & Locking** | Interactive SVG seat map + GA, Redis Lua + Postgres CAS / `SKIP LOCKED`, JobRunr TTL expiry, `150ms` STOMP outbox | Complete | `AcquireHoldUseCase`, `RedisSeatLockAdapter`, `PostgresSeatInventoryAdapter` |
| **Demand & Pricing** | Redis ZSET waiting room, `@RateLimit` AOP, dynamic surge pricing, itemized fees + 18% GST, promo codes | Complete | `WaitingRoomService`, `FeeCalculator`, `QuotePriceUseCase` |
| **Orders & Tickets** | Idempotent checkout, `MockPaymentGateway` + `StripePaymentGateway`, Thymeleaf email outbox, OpenPDF + rotating QR | Complete | `CreateOrderUseCase`, `PayOrderUseCase`, `HmacTotpQrSigner`, `OpenPdfTicketRenderer` |
| **Post-Purchase** | Policy-driven refunds, bulk event cancellation, verified email transfer, capped (`<=115%`) fan-to-fan resale | Complete | `RefundOrderUseCase`, `TransferTicketUseCase`, `ResaleUseCase` |
| **Organizer & Presale** | Organizer Studio, custom venues, poster upload (`ImageStorage`), presale stages/codes, analytics & CSV export | Complete | `OrganizerController`, `PresaleController`, `LocalImageStorageAdapter` |
| **Gate Scanner & Admin** | Rotating QR verification, `event_staff` scoping, offline IndexedDB manifest & sync, Admin moderation & `audit_logs` | Complete | `GateController`, `AdminController`, `ScannerPage.tsx`, `AdminPage.tsx` |
