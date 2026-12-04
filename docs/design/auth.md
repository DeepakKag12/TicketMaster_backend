# Design: Authentication & Account Module

## 1. Ports (`com.showpass.domain.port`)
- `AuthStrategy`: strategy interface (`AuthMethod method()`, `AuthResult authenticate(AuthCommand command)`) with implementations:
  - `PasswordAuthStrategy` (email + Argon2 verification + lockout/rate limit)
  - `GoogleOAuthStrategy` (verifies Google auth code/ID token via Google JWKS/token endpoint when configured; throws `BusinessRuleException` / `SERVICE_UNAVAILABLE` if credentials are placeholders)
- `PasswordHasher`: `String hash(String raw)`, `boolean verify(String raw, String encoded)` → `Argon2PasswordHasher` (BouncyCastle `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`).
- `TokenSigner`: `SignedToken issueAccessToken(UserPrincipal principal)`, `JwtClaims verifyAccessToken(String token)` → `NimbusJwtTokenSigner` (HMAC-SHA256 via `nimbus-jose-jwt`).
- `TokenRevocationStore`: `void revokeAccessToken(String jti, Instant expiresAt)`, `boolean isAccessTokenRevoked(String jti)`, `void revokeAllBefore(UUID userId, Instant cutoff)`, `boolean isIssuedBeforeCutoff(UUID userId, Instant issuedAt)` → `RedisTokenRevocationStore`.
- `RateLimiter`: `RateLimitResult checkAndConsume(String key, int maxRequests, Duration window)` → `RedisRateLimiter` (atomic Redis `INCR` + `EXPIRE` sliding/fixed window).
- `NotificationSender`: `void sendPasswordReset(String toEmail, String fullName, String resetUrl)` → `ConsoleNotificationSender` (when `EMAIL_PROVIDER=console`) and `SmtpNotificationSender` (when `mailpit`/`smtp`, implemented cleanly with `SpringMail` / `JavaMailSender` when enabled).
- `Authorizer`: `UUID requireCurrentUserId()`, `void requireRole(Role... allowed)`, `void requireOwnership(UUID ownerId)`.

## 2. Application Use Cases (`com.showpass.application.usecase.auth`)
- `RegisterUserUseCase` (`@Transactional`): validates uniqueness (case-insensitive email), hashes password with Argon2, creates `USER`, issues access JWT + refresh token family.
- `LoginUseCase`: checks Redis IP/email rate limiter, delegates to `AuthStrategy`, updates/resets lockout counters, issues access JWT + refresh family.
- `RefreshTokenUseCase` (`@Transactional`): hashes incoming opaque refresh token (SHA-256), looks up `refresh_tokens`. If missing → `401 UNAUTHORIZED`. If already `revoked_at != null` OR `rotated_at != null` → **revokes entire `family_id`**, writes audit log, throws `401 TOKEN_REUSE_DETECTED`. Otherwise marks old token rotated and creates next token in family.
- `LogoutUseCase` (`@Transactional`): revokes refresh family + adds access `jti` to Redis revocation store.
- `LogoutEverywhereUseCase` (`@Transactional`): revokes all user refresh token families + sets Redis `auth:revoked-before:<userId>`.
- `PasswordResetUseCase` (`@Transactional`):
  - `requestReset(email)`: if user exists, generates 32-byte random token, saves SHA-256 hash with 30m TTL, invokes `NotificationSender`. Always returns void (`202 Accepted` controller response).
  - `confirmReset(token, newPassword)`: verifies unused non-expired token hash, updates password hash, marks token used, revokes all sessions.
- `UserProfileUseCase` (`@Transactional`): `getMe(userId)` and `updateMe(userId, fullName, phone, savedCityId)`.

## 3. Security & Redis Key Prefixes
- `auth:rl:login:<ip>:<emailHash>` — login rate limit counter (TTL = `RATE_LIMIT_WINDOW_SECONDS`)
- `auth:lockout:<emailHash>` — failed-attempt lockout counter (5 attempts / 15 min)
- `auth:revoked-jti:<jti>` — revoked access token marker (TTL = remaining token lifetime)
- `auth:revoked-before:<userId>` — epoch millis watermark for `logout-all` (TTL = `JWT_ACCESS_EXPIRY_MS`)

## 4. SOLID Checklist
- **S:** `AuthController` and `UserController` only parse HTTP requests/cookies and delegate to single-purpose use cases; hashing, JWT signing, rate limiting, and DB persistence live in dedicated adapters.
- **O:** `AuthStrategy` + `NotificationSender` are resolved by Spring configuration (`EMAIL_PROVIDER`, auth method lookup map) so adding Passkey or SES requires zero changes to core use cases.
- **L:** Both `ConsoleNotificationSender` and `SmtpNotificationSender` honor `NotificationSender` contract (never throwing on valid messages or leaking secrets); `PasswordAuthStrategy` and `GoogleOAuthStrategy` share `AuthStrategy`.
- **I:** Small focused ports (`PasswordHasher`, `TokenSigner`, `TokenRevocationStore`, `RateLimiter`, `NotificationSender`, `Authorizer`).
- **D:** Constructor injection everywhere; `domain` owns all ports and exceptions with zero infrastructure imports.

## 5. Trade-offs
- **Dual storage for revocation:** Refresh token families live in PostgreSQL for durability and reuse-detection forensic integrity; short-lived access token `jti` revocation lives in Redis with automatic TTL expiry so normal requests avoid DB hits while remaining revocable on logout.
- **SHA-256 hashing of refresh/reset tokens:** Refresh and reset tokens are 256-bit CSPRNG strings, so deterministic SHA-256 lookup is both constant-time indexed (`O(1)`) and safe if DB backups leak (unlike Argon2, which is reserved for user-chosen low-entropy passwords).
