# Design: BookMyShow-Style Category-Specific Seat Selection

## Backend Contract Extension
- Add `String eventCategory` to `SeatMapShowtimeSummary` (`SeatHoldModels.java`), populated from `e.category` in `JdbcSeatMapReadAdapter.fetchShowtimeHeader`.
- Add `eventCategory` (`$ref: '#/components/schemas/EventCategory'`) to `SeatMapShowtimeSummary` in `backend/docs/api/openapi.yaml` and regenerate `frontend/src/lib/api-types.generated.ts`.

## Frontend Architecture (`ShowtimeSeatsPage` + `CategorySeatPicker`)
- `ShowtimeSeatsPage` reads `data.showtime.eventCategory` (`SPORTS | MOVIES | CONCERTS | COMEDY | THEATRE | WORKSHOPS`) and renders:
  1. **SPORTS (`SportsStadiumView`):** Interactive SVG circular/oval cricket stadium with outfield, 22-yard pitch, and clickable stand wedges mapped to `sections`. Clicking a stand either selects that GA stand or drills into `SeatCanvasSvg` filtered to that stand (`selectedStandId`) with a "Back to Stadium Overview" button.
  2. **MOVIES (`SeatCanvasSvg` `cinema` variant):** Top "How many seats?" pill bar (`1..6`), tier-grouped rows, and curved **Screen** arc at the bottom ("All eyes this way please!").
  3. **CONCERTS (`ConcertArenaView`):** Top **Main Stage + Thrust** banner, front-of-stage **Fan Pit / GA** quick-stepper cards, and tiered reserved sections behind.
  4. **COMEDY / THEATRE (`SeatCanvasSvg` `auditorium` variant):** Spotlight proscenium stage header and intimate row layout.
  5. **WORKSHOPS (`WorkshopPassPicker`):** Clean pass cards with supplies/duration details and direct `+ / -` quantity stepper to hold passes without a seat grid.
