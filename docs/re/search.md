# Reverse Engineering: Search, Autocomplete & Catalog Filters

## 1. Public Observation Summary
Ticketmaster Discovery exposes unified search across Events, Attractions, and Venues, while public search bars provide instant grouped autocomplete dropdowns and URL-reflected multi-facet filtering (city, category/classification, genre, language, date range, price range, and sort order).

## 2. Behavior, Ranking & Rules
1. **Grouped Autocomplete (`GET /api/v1/search/suggest?q=<query>&city=<optional>`):**
   - Returns up to 5 **Events**, 4 **Attractions**, and 4 **Venues** matching `q` (minimum 2 characters).
   - Keyboard-navigable list grouped by entity type with subtitle metadata (city/date/genre).
2. **Typed Search & Filter Browse (`GET /api/v1/events`, `GET /api/v1/search/events|attractions|venues`):**
   - Filters: `q`, `city` (slug), `category`, `genre`, `language`, `dateFrom`, `dateTo`, `minPrice` (minor units), `maxPrice` (minor units).
   - Quick date presets on frontend (`today`, `tomorrow`, `weekend`, `month`) map cleanly to UTC `dateFrom`/`dateTo` bounds reflected in URL query params.
   - Sort options: `popularity` (default), `date` (earliest upcoming showtime), `price_asc`, `price_desc`.
   - Keyset cursor pagination (`cursor`, `limit`, default 20, max 50) avoids deep `OFFSET` performance degradation.
3. **Typo Tolerance (`"coldplya"` → `Coldplay`):**
   - Weighted PostgreSQL `tsvector` (`A`: title/name, `B`: genre/category/tags, `C`: description) handles full words, stem matching, and multi-term queries.
   - PostgreSQL `pg_trgm` (`similarity(name, q)` / `word_similarity(q, title)`) + `ILIKE '%q%'` fallback ensures misspellings like `"coldplya"` or `"arijt"` still rank **Coldplay** / **Arijit Singh** at the top!

## 3. Verified vs Assumed
| Aspect | Status | Source / Basis |
| :--- | :--- | :--- |
| Discovery API filtering by keyword, city, classification, startDateTime/endDateTime & grouped entity types | **Verified** | Ticketmaster Discovery API v2 public docs |
| Grouped autocomplete (`events`, `attractions`, `venues`), URL-synced filters, sort controls | **Verified** | Public Ticketmaster & BookMyShow search UX |
| PostgreSQL `tsvector` + `pg_trgm` hybrid ranking & base64 keyset cursor pagination | **Assumed** | ShowPass PostgreSQL search design (per CONTEXT.md) |
