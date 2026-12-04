# RE: Interactive Seat Map (`re/seat-map.md`)

## 1. Public Observation (Ticketmaster & BookMyShow Layout)
- **Visual Flow:** Selecting a showtime opens an interactive venue map dominated by a centered curved stage/screen arc (`STAGE`), surrounded by grouped color-coded price/tier sections (`VIP`, `GOLD`, `SILVER`, `BALCONY`, `GENERAL`).
- **Level-of-Detail (Zoom & Pan):** At stadium overview zoom (`< 1.3x`), sections appear as clickable tiered blocks showing section name, starting price, and remaining seat count; zooming in or clicking a section transitions smoothly to individual clickable seat dots arranged along curved or rectilinear rows with aisle gaps (`grid_x`/`grid_y`) and row labels (`A`, `B`, `C`...).
- **Hover & Seat States:** Hovering/focusing a seat displays Section, Row, Seat Number, Type (Standard, Wheelchair/Accessible, VIP), and Face Price (`INR`). Distinct visual cues differentiate:
  - **Available:** Outlined / tier-tinted interactive marker
  - **Selected (Local Draft):** Emerald green checkmark / filled green (`#16A34A`)
  - **Held by Others / Pending:** Muted amber marker with `"Held by another fan"` tooltip (and disabled click)
  - **Sold / Blocked:** Neutral muted gray (disabled)
  - **My Active Hold:** Distinct green locked state (`MINE_LOCKED`)
- **General Admission (GA) Zones:** Standing pits / fan lawns render as clickable zone cards or polygons with remaining ticket count and a quantity stepper rather than individual seat coordinates.
- **BookMyShow-Style UX Touch:** Header bar includes a quick `"How many seats?"` stepper and showtime switcher pills alongside price/accessible filters.

## 2. Inferred Data Model & Endpoint
- **Payload (`GET /api/v1/showtimes/{showtimeId}/seat-map`):**
  - Showtime & Event summary (`eventId`, `eventTitle`, `venueName`, `startTime`, `timezone`, `ticketLimitPerOrder`, `availabilityVersion`)
  - Caller active hold context (`activeHoldToken`, `holdExpiresAt`, `remainingSeconds`) if signed in
  - Ordered `sections[]`: `id`, `name`, `tierType`, `kind` (`RESERVED` | `GENERAL_ADMISSION`), `basePriceMinorUnits`, `colorHex`, `displayOrder`, `gaCapacity`, `gaRemaining`, `availableCount`
  - `seats[]` (compact array for fast transfer & rendering): `showSeatId`, `seatId`, `sectionId`, `rowLabel`, `seatNumber`, `seatType`, `gridX`, `gridY`, `priceMinorUnits`, `status` (`AVAILABLE`, `LOCKED`, `MINE_LOCKED`, `BOOKED`, `BLOCKED`)

## 3. Rules, Edge Cases & Failure Handling
- **10,000+ Seat Performance:** Sections always render eagerly; individual SVG `<g>` seat nodes inside sections outside the zoom threshold stay hidden or virtualized as section summary blocks until zoomed in (`> 1.15x`) or when a section is focused, keeping DOM nodes under ~1,500 on stadium views.
- **Accessible & Filter Modes:** Accessible-only toggle highlights `WHEELCHAIR` seats (dimming non-matching seats while keeping layout spatial context); price filter highlights matching tier range.
- **Keyboard Accessibility:** Each visible seat exposes `role="button"` (or `<button>`), `aria-label` (`"Section Gold, Row A, Seat 12, ₹2,500, Available"`), `aria-pressed`, and roving arrow-key navigation.
- **Failure Handling:** Skeleton placeholder during initial fetch; friendly retry state on network failure; stale-version detection triggers clean snapshot refresh.

## 4. Verified vs Assumed
- **Verified (Public Ticketmaster Help & Discovery Patterns):** Section-to-seat zoom/pan, hover tooltips with section/row/price, green selection checkmark, gray sold/filtered markers, distinct accessible filter toggle, pink/distinct secondary icons (out of scope until Phase 4), and BookMyShow-style seat-quantity selector bar.
- **Assumed:** Ticketmaster splits static venue SVG/geometry JSON (edge-cached) from compact per-showseat availability vectors keyed by seat ID/index and a monotonic map version; ShowPass represents layout via `venue_sections` + `seats(grid_x, grid_y)` + `show_seats` merged in `GET /api/v1/showtimes/{showtimeId}/seat-map`.
