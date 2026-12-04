package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.seatmap.GetAvailabilitySnapshotUseCase;
import com.showpass.application.usecase.seatmap.GetSeatMapUseCase;
import com.showpass.domain.model.SeatHoldModels.AvailabilitySnapshot;
import com.showpass.domain.model.SeatHoldModels.SeatMapView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public read endpoints for showtime seat map layouts and versioned availability snapshots. */
@RestController
@RequestMapping("/api/v1/showtimes")
@Tag(name = "Seats", description = "Interactive seat maps and live versioned availability")
public class SeatMapController {

  private final GetSeatMapUseCase getSeatMapUseCase;
  private final GetAvailabilitySnapshotUseCase getAvailabilitySnapshotUseCase;

  public SeatMapController(
      GetSeatMapUseCase getSeatMapUseCase,
      GetAvailabilitySnapshotUseCase getAvailabilitySnapshotUseCase) {
    this.getSeatMapUseCase = getSeatMapUseCase;
    this.getAvailabilitySnapshotUseCase = getAvailabilitySnapshotUseCase;
  }

  @GetMapping("/{showtimeId}/seat-map")
  @Operation(summary = "Fetch full seat layout, live statuses, GA capacities, and caller hold")
  public ResponseEntity<SeatMapView> getSeatMap(@PathVariable UUID showtimeId) {
    return ResponseEntity.ok(getSeatMapUseCase.execute(showtimeId));
  }

  @GetMapping("/{showtimeId}/availability")
  @Operation(summary = "Compact versioned availability snapshot for resync and polling fallback")
  public ResponseEntity<AvailabilitySnapshot> getAvailability(@PathVariable UUID showtimeId) {
    return ResponseEntity.ok(getAvailabilitySnapshotUseCase.execute(showtimeId));
  }
}
