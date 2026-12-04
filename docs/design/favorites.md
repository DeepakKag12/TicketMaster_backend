# Design: Polymorphic Favorites & Follows

## 1. Port & Use Case
- `FavoriteStore` port (`com.showpass.domain.port.FavoriteStore`):
  - `boolean targetExists(FavoriteTargetType type, UUID targetId)`
  - `void addFavorite(UUID userId, FavoriteTargetType type, UUID targetId, Instant now)`
  - `void removeFavorite(UUID userId, FavoriteTargetType type, UUID targetId)`
  - `long countFollowers(FavoriteTargetType type, UUID targetId)`
  - `boolean isFavorited(UUID userId, FavoriteTargetType type, UUID targetId)`
  - `List<FavoriteEntry> listByUser(UUID userId, FavoriteTargetType optionalFilter)`
- `FavoritesUseCase` (`@Transactional`):
  - `add(type, targetId)` -> validates target exists (`404` otherwise), idempotently inserts favorite, returns `{ targetType, targetId, favorited: true, followerCount }`.
  - `remove(type, targetId)` -> idempotently deletes favorite, returns `{ targetType, targetId, favorited: false, followerCount }`.
  - `listMine(optionalType)` -> returns hydrated summaries for Events, Attractions, and Venues plus `ids` list.

## 2. SOLID Checklist
- **S:** `FavoriteController` handles HTTP path/enum binding; `FavoritesUseCase` enforces existence & ownership (`Authorizer`); `JdbcFavoriteStore` handles SQL.
- **O:** Adding a new `FavoriteTargetType` works uniformly through a single polymorphic store.
- **L:** Uniform behavior across all three target types (`EVENT`, `ATTRACTION`, `VENUE`).
- **I:** `FavoriteStore` contains only favorite/follow operations.
- **D:** Constructor injection only.
