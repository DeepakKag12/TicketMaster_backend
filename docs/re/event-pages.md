# Reverse Engineering: Event, Artist & Venue Detail Pages

## 1. Public Observation Summary
Ticketmaster event pages surface clear ticket-status banners, price range bounds, `ticketLimit` purchase caps, `info` / `pleaseNote` / `accessibility` disclaimers, billed attractions, and venue maps. BookMyShow complements this with a scannable date-pill strip and venue-grouped showtime slots colored Green (available), Orange (filling fast), or Grey (sold out).

## 2. Inferred Data Contracts & Rules
1. **Event Detail (`GET /api/v1/events/{slug}`):**
   - Core metadata: `id`, `title`, `slug`, `description`, `category`, `genre`, `language`, `durationMins`, `ageRating`, `posterUrl`, `bannerUrl`, `tags`, `isHighDemand`.
   - Status & notices: `status` (`ON_SALE`, `OFF_SALE`, `SOLD_OUT`, `CANCELLED`, `POSTPONED`, `RESCHEDULED`), `onSaleAt` (drives countdown when `OFF_SALE`), `ticketLimitPerOrder`, `info`, `pleaseNote`, `accessibilityInfo`.
   - Computed `priceRange`: `{ minMinorUnits, maxMinorUnits, currency }` across venue section base prices.
   - Ordered `attractions[]` (headliner first via `billing_order`).
   - `showtimesByVenue[]`: grouped by venue (`venueId`, `name`, `slug`, `cityName`, `address`, `latitude`, `longitude`, `timezone`, `parkingInfo`, `accessibilityInfo`) -> `slots[]` (`showtimeId`, `startTime`, `endTime`, `localDate`, `localTime`, `status`, `availabilityStatus` [`AVAILABLE` | `FILLING_FAST` | `SOLD_OUT`], `availableSeats`, `totalSeats`, `minPriceMinorUnits`).
   - `relatedEvents[]`: up to 6 upcoming events in same category/city ("You might also like").
2. **Attraction Detail (`GET /api/v1/attractions/{slug}`):**
   - `id`, `name`, `slug`, `bio`, `primaryGenre`, `imageUrl`, `bannerUrl`, `socialLinks`, `followerCount`, `upcomingEvents[]`.
3. **Venue Detail (`GET /api/v1/venues/{slug}`):**
   - `id`, `name`, `slug`, `cityName`, `citySlug`, `address`, `latitude`, `longitude`, `timezone`, `parkingInfo`, `accessibilityInfo`, `totalCapacity`, `followerCount`, `sections[]` (tier name, kind, price), `upcomingEvents[]`.

## 3. Verified vs Assumed
| Aspect | Status | Source / Basis |
| :--- | :--- | :--- |
| Discovery API fields: `ticketLimit`, `info`, `pleaseNote`, `accessibility`, `priceRanges`, `dates.status.code` | **Verified** | Ticketmaster Discovery API v2 schema docs |
| BookMyShow date pill strip + venue-grouped showtime availability indicators (Green / Orange / Grey) | **Verified** | BookMyShow public event/showtime UI behavior |
| Availability threshold (`< 30%` remaining seats = `FILLING_FAST` Orange; `0` = `SOLD_OUT` Grey) | **Assumed** | ShowPass derived seat inventory ratio rule |
