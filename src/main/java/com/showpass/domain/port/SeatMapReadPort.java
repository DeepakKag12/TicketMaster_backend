package com.showpass.domain.port;

import com.showpass.domain.model.SeatHoldModels.AvailabilitySnapshot;
import com.showpass.domain.model.SeatHoldModels.SeatMapView;
import java.util.Optional;
import java.util.UUID;

/** Read-only query port serving showtime seat layouts and versioned availability snapshots. */
public interface SeatMapReadPort {

  Optional<SeatMapView> findSeatMap(UUID showtimeId, UUID currentUserId, int maxSeatsPerOrder);

  Optional<AvailabilitySnapshot> findAvailabilitySnapshot(UUID showtimeId, UUID currentUserId);
}
