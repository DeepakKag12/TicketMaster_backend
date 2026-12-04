# Design: Interactive Seat Map (`design/seat-map.md`)

## 1. Backend Design
- **Ports:** `SeatMapReadPort` (`com.showpass.domain.port`) providing `findSeatMap(UUID showtimeId, UUID currentUserId)` and `findAvailabilitySnapshot(UUID showtimeId, UUID currentUserId)`.
- **Adapter:** `JdbcSeatMapReadAdapter` (`com.showpass.infrastructure.persistence.jdbc`) executing optimized single-pass queries joining `showtimes`, `events`, `venues`, `venue_sections`, `showtime_ga_inventory`, `seats`, and `show_seats`.
- **Use Cases:** `GetSeatMapUseCase` and `GetAvailabilitySnapshotUseCase` (`com.showpass.application.usecase.seatmap`).
- **Controller:** `SeatMapController` (`@RequestMapping("/api/v1/showtimes")`) exposing:
  - `GET /api/v1/showtimes/{showtimeId}/seat-map`
  - `GET /api/v1/showtimes/{showtimeId}/availability`
- **Caller Hold Overlay:** When `Authorizer.currentUserOptional()` returns an authenticated `UserPrincipal`, seats locked by `userId` with `locked_until > now()` map to `MINE_LOCKED` (never exposing other users' `userId`). Also attaches `activeHold` summary (`holdToken`, `expiresAt`, `remainingSeconds`) if the caller has an active hold on that showtime.

## 2. Frontend Design (`/showtimes/:showtimeId/seats`)
- **Feature Slice (`src/features/seatmap/`):**
  - `api/seatmap-api.ts`: typed fetchers from OpenAPI generated types + hold create/get/release APIs.
  - `hooks/use-seat-map.ts`: TanStack Query hook (`GET /seat-map`), active hold rehydration (`sessionStorage` + server `activeHold`), local draft tray state, ticket-limit guardrails.
  - `components/SeatCanvasSvg.tsx`: pure custom `<svg>` renderer (`STAGE` curved arc, color-coded section blocks, zoom/pan/pinch-zoom controls, lazy seat rendering at stadium scale `> 1,200` seats when zoom `< 1.25x`, keyboard arrow navigation + ARIA labels).
  - `components/SeatTraySidebar.tsx`: Best Available mode toggle, Selected Seat Tray + GA zone quantity steppers + subtotal breakdown.

## 3. SOLID Checklist
- **S:** `SeatMapController` delegates purely to read use cases; SVG canvas only renders props while `useSeatMap` manages state.
- **O:** Section kinds (`RESERVED` vs `GENERAL_ADMISSION`) extend via map/switch dispatch on layout metadata.
- **L:** Any `SeatMapReadPort` adapter preserves `MINE_LOCKED` isolation and monotonic `availabilityVersion`.
- **I:** `SeatMapReadPort` is cleanly separated from write-side `SeatInventory` (CQRS read/write split).
- **D:** Use cases depend strictly on `SeatMapReadPort` and `Authorizer`.
