# `com.showpass.application`

Application layer orchestrating use cases, transactions, policies, and DTOs:
- `usecase/<module>/` — single-purpose transactional use cases
- `service/` — application services and readiness orchestration
- `dto/` — internal command/query records
- `policy/` — reusable business rules and limits

**Dependency rule (enforced by ArchUnit):** `application` depends only on `domain` (and standard library / Spring `@Transactional` abstractions), never on `interfaces` or `infrastructure`.
