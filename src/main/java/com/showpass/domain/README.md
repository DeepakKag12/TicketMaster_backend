# `com.showpass.domain`

Pure domain layer (hexagonal core):
- `model/` — core domain entities and status enums
- `vo/` — immutable value objects (`Money`, `SeatRef`, `OrderNumber`)
- `exception/` — domain exceptions and stable `ErrorCode` catalog
- `port/` — outbound and security/time ports implemented by adapters

**Dependency rule (enforced by ArchUnit):** `domain` has zero dependencies on `application`, `infrastructure`, `interfaces`, Spring, or JPA.
