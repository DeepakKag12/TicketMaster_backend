# Reverse Engineering: Home Feed & City Discovery

## 1. Public Observation Summary
Ticketmaster and BookMyShow both lead with a location-scoped home experience: a high-impact hero carousel for marquee tours and matches, followed by horizontal shelf carousels segmented by popularity, immediacy ("This Weekend"), and primary entertainment categories (Concerts, Sports, Comedy, Theatre, Movies, Workshops).

## 2. Behavior, Caching & Rules
1. **City Personalization (`GET /api/v1/home?city=<slug>`):**
   - When `city` is specified (e.g. `mumbai`), local showtimes in that city are prioritized in **Recommended in <City>** and **This Weekend**, while **Hero Featured** and **Trending Across India** surface top national high-demand events so smaller cities never see an empty home page.
   - If `city` is omitted, defaults to popular national events and all active cities.
2. **Modular Shelf Architecture:**
   - Response returns: `city`, `hero` (up to 6 featured/high-demand events with banner metadata, date span, starting price), `shelves` (ordered list of `{ id, title, subtitle, categoryFilter, events[] }`).
   - Category shelves ("Concerts", "Sports", "Stand-Up Comedy", "Theatre & Plays", "Movies", "Workshops") each return up to 10 cards with a "See all" filter query payload.
3. **Caching & Invalidation:**
   - Home feed payloads are anonymous/city-scoped and expensive to aggregate across showtimes & min-prices, making them ideal for read-through Redis caching (`showpass:home:<citySlug|all>`, TTL = 120s).
   - User-specific favorite flags (`isFavorited`) are merged cleanly on the client from `/api/v1/favorites` or lightweight user overlay so the cached home payload remains shared across all visitors!

## 3. Verified vs Assumed
| Aspect | Status | Source / Basis |
| :--- | :--- | :--- |
| City picker filtering + hero banner + category shelves ("See all") | **Verified** | BookMyShow public home layout & Ticketmaster browse pages |
| `FeedSectionProvider` plugin strategy + Redis 120s city-keyed cache | **Assumed** | ShowPass Open/Closed extensible architecture & caching policy |
