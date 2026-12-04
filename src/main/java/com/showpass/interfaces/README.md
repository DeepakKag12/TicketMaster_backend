# `com.showpass.interfaces`

Inbound adapters (HTTP REST & WebSocket/STOMP):
- `rest/controller/` — thin `@RestController` classes delegating immediately to use cases
- `rest/advice/` — RFC 7807 `ProblemDetail` global exception mapping
- `rest/filter/` — HTTP filters (e.g. `X-Request-Id` MDC filter)
- `rest/dto/` — immutable request/response Java records with Bean Validation
- `ws/` — STOMP message controllers and subscriptions

**Dependency rule (enforced by ArchUnit):** Controllers are thin, never annotated with `@Transactional`, and never import `infrastructure.persistence`.
