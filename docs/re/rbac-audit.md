# Reverse-Engineering Study: RBAC & Audit Trail

## Scope & Guardrails
Observed from standard multi-role ticketing governance (Customer, Event Organizer, Gate Staff, Platform Admin) and compliance audit logging best practices.

## Verified Public Concepts
1. **Role Separation:**
   - **USER (Fan):** Browse, hold, buy, view QR, transfer, list/buy resale, request refund.
   - **ORGANIZER:** Manage *only* their own organizer profile, venues, events, showtimes, presale stages/codes, event staff, and analytics/exports.
   - **SCANNER (Event Staff):** Assigned per-event in `event_staff`; can verify tickets and download offline manifests only for assigned events.
   - **ADMIN:** Platform-wide governance — approve/suspend organizer profiles, moderate events, view system audit logs, and trigger platform-wide actions.
2. **Audit Trail:** Sensitive mutations (role/status changes, event cancellation/postponement, organizer approval, presale creation, gate check-in overrides, admin moderation) record `actor_id`, `action`, `target_type`, `target_id`, `metadata` (JSONB), `ip_address`, and `created_at`.

## Assumed / Inferred Architecture
- **Defense in Depth:** Both Spring Security URL rules (`SecurityConfig`) and application-layer `Authorizer` checks (`requireRole(...)`, `requireOwnershipOrAdmin(...)`, `requireEventStaffOrOwner(...)`) enforce access control.
- **Immutable Append-Only `audit_logs`:** Existing `V1` `audit_logs` table is written via `AuditLogger` inside business transactions or immediately after security-critical events, never updated or deleted by users.
- **Permissions Matrix (`docs/permissions.md`):** Documents every role × endpoint × resource-ownership rule cleanly for security audits and onboarding.
