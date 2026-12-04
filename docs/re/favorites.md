# Reverse Engineering: Favorites & Follows

## 1. Public Observation Summary
Ticketmaster lets fans save favorite events, artists/teams (attractions), and venues using a heart/follow icon across cards and detail headers, displaying follower counts and surfacing saved items in a dedicated Favorites section.

## 2. Flow, Rules & States
1. **Polymorphic Target Model:**
   - `targetType` ∈ `{ EVENT, ATTRACTION, VENUE }`, `targetId` (UUID), unique constraint `(user_id, target_type, target_id)`.
2. **Endpoints (Authenticated):**
   - `GET /api/v1/favorites?type=<optional>`: returns saved targets hydrated with summary cards (title/name, slug, image, subtitle, category/genre) plus raw `items` map so the frontend can highlight hearts optimistically across all pages.
   - `PUT /api/v1/favorites/{targetType}/{targetId}`: idempotent favorite/follow (`200` returning updated `followerCount` + `favorited: true`). Validates that target entity actually exists (`404` otherwise).
   - `DELETE /api/v1/favorites/{targetType}/{targetId}`: idempotent unfavorite/unfollow (`200` returning updated `followerCount` + `favorited: false`).
3. **Public Follower Counts:**
   - `GET /api/v1/attractions/{slug}` and `GET /api/v1/venues/{slug}` expose `followerCount` (and `isFavorited` when bearer token is present, `false` when anonymous).
4. **Optimistic UI:**
   - Heart clicks update TanStack Query cache immediately (`onMutate`), roll back on API error, and prompt login (preserving action intent) if visitor is unauthenticated.

## 3. Verified vs Assumed
| Aspect | Status | Source / Basis |
| :--- | :--- | :--- |
| Heart/follow icons on events, artists, and venues + dedicated My Favorites area | **Verified** | Public Ticketmaster / BookMyShow UI pattern |
| Polymorphic `(user_id, target_type, target_id)` unique table + idempotent `PUT`/`DELETE` API | **Assumed** | ShowPass normalized schema and REST design |
