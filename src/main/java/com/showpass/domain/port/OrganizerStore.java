package com.showpass.domain.port;

import com.showpass.domain.model.DeliveryModels.EventAnalytics;
import com.showpass.domain.model.DeliveryModels.EventCreateInput;
import com.showpass.domain.model.DeliveryModels.EventUpdateInput;
import com.showpass.domain.model.DeliveryModels.OrganizerEventSummary;
import com.showpass.domain.model.DeliveryModels.OrganizerProfile;
import com.showpass.domain.model.DeliveryModels.OrganizerVenueView;
import com.showpass.domain.model.DeliveryModels.ShowtimeCreateInput;
import com.showpass.domain.model.DeliveryModels.VenueCreateInput;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Port for Organizer Studio persistence and reporting queries. */
public interface OrganizerStore {

  OrganizerProfile getOrCreateProfile(UUID userId);

  OrganizerProfile upsertProfile(
      UUID userId, String displayName, String supportEmail, String gstin);

  List<OrganizerVenueView> listVenues();

  OrganizerVenueView createVenue(VenueCreateInput input);

  List<OrganizerEventSummary> listEvents(UUID organizerId, boolean includeAll);

  UUID createEvent(UUID organizerId, EventCreateInput input);

  void updateEvent(UUID eventId, UUID actorId, boolean isAdmin, EventUpdateInput input);

  UUID createShowtime(UUID eventId, UUID actorId, boolean isAdmin, ShowtimeCreateInput input);

  EventAnalytics getEventAnalytics(UUID eventId, UUID actorId, boolean isAdmin);

  String exportEventCsv(UUID eventId, UUID actorId, boolean isAdmin);

  Optional<UUID> findEventOwner(UUID eventId);
}
