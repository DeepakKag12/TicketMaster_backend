# Design: Catalog Search & Filtering

## 1. Port & Implementation
- `SearchEngine` port (`com.showpass.domain.port.SearchEngine`):
  - `SearchSuggestions suggest(String query, String citySlug)`
  - `CursorPage<EventSummary> searchEvents(EventSearchQuery query)`
  - `CursorPage<AttractionSummary> searchAttractions(String query, String cursor, int limit)`
  - `CursorPage<VenueSummary> searchVenues(String query, String citySlug, String cursor, int limit)`
- `PostgresFtsSearchEngine` (`infrastructure/search`):
  - Uses parameterized `NamedParameterJdbcTemplate` queries.
  - Combines `websearch_to_tsquery('english', :q)` against GIN-indexed `search_vector` with `pg_trgm` `GREATEST(similarity(name, :q), word_similarity(:q, name)) >= 0.22` (plus `ILIKE` prefix match) so typos like `"coldplya"` match `"Coldplay"` cleanly.
  - Supports filtering by `city`, `category`, `genre`, `language`, `dateFrom`, `dateTo`, `minPriceMinor`, `maxPriceMinor` and sorting by `popularity`, `date`, `price_asc`, `price_desc`.
  - Keyset cursor encodes `(sortPrimaryValue, uuid)` in URL-safe Base64 so pagination stays consistent and `O(log N)` indexed.

## 2. SOLID Checklist
- **S:** Query building and ranking live inside `PostgresFtsSearchEngine`; cursor encode/decode lives in a small `CursorCodec` helper; REST controller binds query params only.
- **O:** Swapping PostgreSQL FTS for OpenSearch/Meilisearch requires only a new `SearchEngine` bean behind configuration.
- **L:** Any `SearchEngine` implementation satisfies identical `SearchEngineContract` behavior for filters, sorting, and typo fallback.
- **I:** `SearchEngine` focuses strictly on read/search operations.
- **D:** `SearchCatalogUseCase` and `BrowseEventsUseCase` inject `SearchEngine` interface.
