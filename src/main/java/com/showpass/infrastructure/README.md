# `com.showpass.infrastructure`

Adapters implementing domain/application ports and framework plumbing:
- `persistence/` — JPA entities, Spring Data repositories, JDBC/native SQL adapters, Flyway
- `redis/` — Redis locks (Redisson), rate limiters, caches, pub/sub
- `jobs/` — JobRunr scheduled and async background workers
- `payments/`, `email/`, `realtime/`, `search/`, `storage/` — strategy implementations
- `security/` — stateless JWT, Argon2 hashing, Spring Security filters
- `config/` — typed `@ConfigurationProperties`, startup environment validation, OpenAPI, Clock

**Dependency rule:** Implements ports defined in `domain` / `application`.
