# Design: Home Feed & Redis Read-Through Caching

## 1. Ports & Extensibility (`FeedSectionProvider`)
- `FeedSectionProvider` (domain/application interface):
  - `String sectionId()`
  - `int displayOrder()`
  - `Optional<FeedShelf> buildShelf(String citySlug, CatalogReadPort catalogReadPort)`
- Concrete Spring `@Component` beans implementing `FeedSectionProvider`:
  - `RecommendedFeedProvider` (order 10 — top upcoming events in selected city)
  - `TrendingFeedProvider` (order 20 — highest popularity across India)
  - `ThisWeekendFeedProvider` (order 30 — events with showtimes in upcoming Fri–Sun window)
  - `CategoryFeedProviders` (orders 40..90 — one bean/factory per `EventCategory`: Concerts, Sports, Comedy, Theatre, Movies, Workshops)
- `HomeFeedUseCase` injects `List<FeedSectionProvider>`, sorts by `displayOrder()`, and builds the home response without conditional branching per shelf type (strict Open/Closed Principle).

## 2. Caching Strategy (Spring Cache + Redis)
- `CacheConfig` registers `RedisCacheManager` with JSON serialization (`GenericJackson2JsonRedisSerializer` or `Jackson2JsonRedisSerializer` configured cleanly with `JavaTimeModule`) and explicit per-cache TTLs:
  - `home-feed` (`showpass:cache:home-feed::<city>`): **TTL 2 minutes**
  - `events-list` (`showpass:cache:events-list::<key>`): **TTL 60 seconds**
  - `event-detail` (`showpass:cache:event-detail::<slug>`): **TTL 2 minutes**
  - `cities-list` (`showpass:cache:cities-list::all`): **TTL 15 minutes**
- `CatalogCacheInvalidator` provides explicit `@CacheEvict` hooks invoked whenever event/showtime inventory mutates (Phase 2/5).

## 3. SOLID Checklist
- **S:** `HomeFeedUseCase` coordinates shelf providers; SQL aggregation queries live in `JdbcCatalogReadAdapter`.
- **O:** Adding a new shelf (e.g., "Just Announced") only adds a `FeedSectionProvider` bean; `HomeFeedUseCase` requires zero edits.
- **L:** Every `FeedSectionProvider` returns `Optional.empty()` cleanly when no matching events exist rather than returning null.
- **I:** `CatalogReadPort` is separate from `AuthUserStore` and `FavoriteStore`.
- **D:** Constructor injection only; `HomeFeedUseCase` depends on `CatalogReadPort` and `List<FeedSectionProvider>`, never JDBC directly.
