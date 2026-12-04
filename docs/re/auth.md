# Reverse Engineering: Authentication & Account Flows

## 1. Public Observation Summary
Ticketmaster separates fan sign-in and account recovery into a unified account gateway supporting password-based sign-in, social/SSO or passkey identity linking, "Keep me signed in" session persistence, and multi-step password reset. Publicly observable error messaging on login and password recovery avoids disclosing whether an email exists.

## 2. User Flows & States
1. **Registration (`POST /api/v1/auth/register`):**
   - Inputs: `fullName`, `email`, `password` (strong policy), optional `phone`, optional `savedCityId`.
   - Duplicate email behavior: returns a generic conflict/error or safe guidance without leaking account metadata; password hashed with Argon2id.
   - Issues short-lived JWT access token (`15m`) + rotating opaque refresh token in `httpOnly`, `SameSite=Lax`, `Secure` (in prod) cookie.
2. **Sign-In (`POST /api/v1/auth/login`):**
   - Inputs: `email`, `password`, `keepMeSignedIn` (boolean).
   - `keepMeSignedIn=true` uses full `JWT_REFRESH_EXPIRY_MS` (7 days) persistent cookie; `false` creates a session cookie (no `Max-Age`) with shorter server expiry.
   - Generic error (`401 INVALID_CREDENTIALS`, `"Invalid email or password"`) regardless of whether email is absent or password is wrong.
   - Failed attempts increment Redis rate-limit/lockout counters (`429 RATE_LIMITED` with `Retry-After`).
3. **Google OAuth (`POST /api/v1/auth/google` / `/api/v1/auth/google/callback`):**
   - Verifies Google identity token/code when `GOOGLE_CLIENT_ID`/`GOOGLE_CLIENT_SECRET` are configured; disabled cleanly (`503` / clear status flag) when placeholders are active.
   - Links or provisions `oauth_accounts` by `(provider, provider_user_id)` or verified email.
4. **Refresh Rotation & Reuse Detection (`POST /api/v1/auth/refresh`):**
   - Refresh tokens belong to a `family_id`. Each refresh atomically marks the old token `rotated_at` and mints a new token in the same family.
   - **Reuse detection:** Presenting an already-rotated/revoked token revokes the entire token family immediately (`401 TOKEN_REUSE_DETECTED`), forcing re-authentication.
5. **Logout & Logout Everywhere (`POST /api/v1/auth/logout`, `POST /api/v1/auth/logout-all`):**
   - Revokes current refresh family + inserts current access JWT `jti` into Redis revocation store until its natural `exp`.
   - `logout-all` revokes every active refresh token family for the user and writes a `revoked_before` watermark in Redis so all previously issued access tokens are rejected immediately.
6. **Forgot / Reset Password (`POST /api/v1/auth/forgot-password`, `POST /api/v1/auth/reset-password`):**
   - `forgot-password` ALWAYS returns `202 Accepted` with identical generic copy (`"If an account exists for that email, reset instructions have been sent."`) to prevent user enumeration.
   - Generates high-entropy single-use token (hashed in DB, 30-minute TTL), dispatched via `NotificationSender`.
   - `reset-password` validates token hash + expiry + unused state, updates Argon2 hash, consumes token, and revokes all existing sessions.
7. **Account Area (`GET /api/v1/users/me`, `PATCH /api/v1/users/me`):**
   - Updates `fullName`, `phone`, `savedCityId` (never `role` or `email` directly).

## 3. Verified vs Assumed
| Aspect | Status | Source / Basis |
| :--- | :--- | :--- |
| Sign-in/Register entry point, strong password expectations, "Keep me signed in" persistence, Forgot Password code/link flow | **Verified** | Ticketmaster Help Center public account & password reset documentation |
| Generic anti-enumeration responses on login and forgot-password | **Verified / Standard Practice** | Observed standard OWASP / Ticketmaster anti-enumeration UX pattern |
| Exact internal token family rotation + Redis `jti` revocation schema | **Assumed** | Inferred standard high-security JWT + refresh-rotation architecture |
| Optional Google OAuth callback endpoint shape | **Assumed** | Inferred standard OAuth2 authorization code / ID token exchange |
