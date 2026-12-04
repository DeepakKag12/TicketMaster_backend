# Reverse Engineering: Role Separation & Access Control

## 1. Public Observation Summary
Ticketmaster cleanly separates the consumer **Fan Account** (`ticketmaster.com`) from organizer and venue operations (**TM1 / Organizer Portal** and **TM1 Entry** gate tools). Fans can browse, favorite, buy, transfer, and resell tickets, whereas event authoring, manifest control, analytics, and gate scanning sit behind privileged organizer/staff routes and enterprise roles.

## 2. Role Taxonomy & Boundaries
1. **Roles in ShowPass (`Role` enum):**
   - `USER`: Consumer fan. Can view public catalog, manage own profile/favorites, hold/buy/transfer/resell own tickets.
   - `ORGANIZER`: Event creator & venue operator. Inherits fan capabilities plus `/api/v1/organizer/**` and `/api/v1/scanner/**` (scoped strictly to events owned by `organizer_id` via `Authorizer`).
   - `ADMIN`: Platform administrator. Full access to `/api/v1/admin/**` (audit logs, DLQ, platform config) and cross-tenant moderation.
2. **Enforcement Layers:**
   - **API Route Security:** `SecurityFilterChain` + `@PreAuthorize("hasRole('ORGANIZER') or hasRole('ADMIN')")` / `@PreAuthorize("hasRole('ADMIN')")` returning `401` (unauthenticated) or `403` (wrong role) as RFC 7807 `ProblemDetail`.
   - **Resource Ownership (`Authorizer` port):** Even if authenticated as `ORGANIZER`, modifying or inspecting another organizer's event throws `ForbiddenException` (`403`).
   - **Frontend Route Guards:** `ProtectedRoute` redirects unauthenticated users to login (preserving `returnTo` path) and `RoleGuard` blocks `USER` from `/organizer/**` and `/admin/**` with an explicit Access Denied screen rather than silently hiding broken controls.
   - **Header & Navigation Separation:** Fan nav shows "List Your Show" link/CTA; Organizer Studio & Admin Console entries appear conditionally only when the authenticated JWT role permits them.

## 3. Verified vs Assumed
| Aspect | Status | Source / Basis |
| :--- | :--- | :--- |
| Separation between public fan portal (`ticketmaster.com`) and TM1 Organizer/Entry tooling | **Verified** | Public Ticketmaster business/product documentation |
| Unified account table with `USER`, `ORGANIZER`, `ADMIN` roles + `Authorizer` ownership checks | **Assumed** | ShowPass single-platform RBAC architecture (simplifies portfolio demo login vs separate databases) |
