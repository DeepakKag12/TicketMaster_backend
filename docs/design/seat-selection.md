# Design: Seat Selection & Best-Available Strategies (`design/seat-selection.md`)

## 1. Domain & Application Interfaces (OCP Strategy Pattern)
- **Mode Enum:** `SeatSelectionMode` (`MANUAL`, `BEST_AVAILABLE`, `GENERAL_ADMISSION`).
- **Strategy Interface (`com.showpass.domain.port.SeatSelectionStrategy`):**
  - `SeatSelectionMode mode()`
  - `HoldAcquisitionPlan selectAndLock(SeatSelectionCommand cmd)` — invoked inside `AcquireHoldUseCase`'s transaction after Layer-1 fast gate (for manual) and limit checks.
- **Factory Bean Map (`SeatSelectionStrategyFactory`):** Injects `List<SeatSelectionStrategy>` via Spring constructor injection and builds an immutable `Map<SeatSelectionMode, SeatSelectionStrategy>`. Adding a future strategy (e.g., `ACCESSIBLE_COMPANION`) requires zero edits to `AcquireHoldUseCase`.

## 2. Concrete Strategies
1. **`ManualSelectionStrategy`**:
   - Validates `1..limit` deduplicated `seatIds`.
   - Calls `SeatLockManager.tryAcquireBatch(...)` (Redis Lua).
   - Calls `SeatInventory.lockManualSeats(...)` (PostgreSQL conditional `UPDATE`).
   - On partial/full contention (`409 SEAT_TAKEN`), compensates Redis keys, finds `unavailableSeatIds`, and queries nearby `SuggestedSeat` alternatives in same section/price tier.
2. **`BestAvailableStrategy`**:
   - Accepts `quantity`, optional `sectionId`, optional `tierType`, `accessibleOnly`, `allowSplit`.
   - Queries candidate `AVAILABLE` (or expired `LOCKED`) rows in `show_seats` joined with `seats` + `venue_sections` ordered by desirability using `SELECT ... FOR UPDATE SKIP LOCKED` inside PostgreSQL!
   - **Adjacency Scoring:** Groups candidate locked rows by `(section_id, row_label)` ordered by `grid_x`. Scans contiguous runs of length `quantity` with `seat_number` / `grid_x` gap `<= 1` (preventing splitting across wide aisle gaps unless splitting fallback triggers). Ranks candidate contiguous runs by `(tier_display_order, min grid_y [front-most row], abs(run_center_x - row_midpoint_x) [center-most])`.
   - **Split Fallback:** If no contiguous block of size `quantity` exists: rejects with `409 NO_CONTIGUOUS_SEATS` when `!allowSplit`; otherwise picks highest-ranked individual seats and flags `splitWarning = true`.
3. **`GeneralAdmissionStrategy`**:
   - Validates `sectionId` (`kind = 'GENERAL_ADMISSION'`) and `quantity >= 1`.
   - Executes atomic counter update `UPDATE showtime_ga_inventory SET sold_or_held = sold_or_held + :qty ... WHERE sold_or_held + :qty <= capacity`.

## 3. SOLID Checklist
- **S:** Limit validation, idempotency, strategy execution, and outbox recording stay decoupled.
- **O:** Strategy map enables adding new selection algorithms without touching `AcquireHoldUseCase`.
- **L:** Every `SeatSelectionStrategy` guarantees zero double-hold invariants on return or throws typed `DomainException` / `SeatTakenException`.
- **I:** Strategies depend only on `SeatInventory`, `SeatLockManager`, and `Clock`.
- **D:** Constructor injection throughout; PostgreSQL `SKIP LOCKED` isolated inside infrastructure `SeatInventory`.
