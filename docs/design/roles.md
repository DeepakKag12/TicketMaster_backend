# Design: Role-Based Access Control & Ownership

## 1. Architecture
- `Role` enum (`USER`, `ORGANIZER`, `ADMIN`) stored on `users.role` and embedded as `role` claim in signed JWT access tokens.
- `JwtAuthenticationFilter` validates JWT signature + `exp` + Redis revocation (`auth:revoked-jti` and `auth:revoked-before`) and populates `SecurityContextHolder` with `AuthenticatedPrincipal(userId, email, role)` and Spring authority `ROLE_<ROLE>`.
- `Authorizer` port (`domain.port.Authorizer`) implemented by `SpringSecurityAuthorizer`:
  - `currentPrincipal()` / `requireCurrentUserId()`
  - `hasRole(Role...)`
  - `requireOwnershipOrAdmin(UUID resourceOwnerId)`
- Method-level annotations `@PreAuthorize("hasRole('ORGANIZER') or hasRole('ADMIN')")` and `@PreAuthorize("hasRole('ADMIN')")` protect organizer/admin endpoints alongside HTTP path matchers in `SecurityConfig`.

## 2. SOLID Checklist
- **S:** Authorization logic is centralized in `SpringSecurityAuthorizer` + `SecurityConfig`, never duplicated inline across controllers.
- **O:** Adding a future `SCANNER_STAFF` role only extends `Role` and security rules without rewriting use cases.
- **L:** `SpringSecurityAuthorizer` adheres strictly to `Authorizer` contract, throwing `UnauthorizedException` (401) or `ForbiddenException` (403).
- **I:** `Authorizer` exposes minimal caller-context and ownership methods.
- **D:** Application use cases depend only on `com.showpass.domain.port.Authorizer`.

## 3. Trade-offs
- Storing the role inside the short-lived (15m) JWT eliminates a DB query on every authenticated API call, while Redis `auth:revoked-before` ensures immediate revocation when roles or passwords change.
