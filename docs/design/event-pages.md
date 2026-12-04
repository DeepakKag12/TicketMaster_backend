# Design: Event, Attraction & Venue Detail Pages

## 1. Use Cases & Read Models
- `GetEventDetailUseCase`:
  - Fetches event, ordered attractions (`event_attractions`), venue-grouped showtimes, min/max section prices, and live seat availability ratios per showtime (`COUNT(*) FILTER (WHERE status='AVAILABLE')` + `ga_available_count`).
  - Computes `ShowtimeAvailability`: `SOLD_OUT` (0 available or status `SOLD_OUT`/`CANCELLED`/`POSTPONED`), `FILLING_FAST` (< 30% available), `AVAILABLE` (>= 30% available).
  - Fetches up to 6 related events in the same category/city.
  - Caches shared public payload in Redis (`event-detail`, TTL 2m).
- `GetAttractionDetailUseCase`: fetches attraction profile, upcoming events, follower count, and caller's follow state (`isFavorited` via `Authorizer.currentPrincipal()`).
- `GetVenueDetailUseCase`: fetches venue details, layout metadata, sections with prices, upcoming events at venue, follower count, and caller's follow state.

## 2. SOLID Checklist
- **S:** Availability classification lives in a pure domain helper (`AvailabilityClassifier`); SQL joins stay in `JdbcCatalogReadAdapter`.
- **O:** `CatalogCacheInvalidator` cleanly decouples eviction hooks from read use cases.
- **L:** Shared summary projection (`EventSummary`) is reused consistently across Home, Search, Related Events, Attraction, and Venue responses.
- **I:** Dedicated read ports per query shape.
- **D:** Constructor injection; domain models carry zero JPA/Web dependencies.
