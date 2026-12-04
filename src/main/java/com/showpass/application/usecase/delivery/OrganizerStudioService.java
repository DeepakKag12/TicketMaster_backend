package com.showpass.application.usecase.delivery;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.DeliveryModels.EventAnalytics;
import com.showpass.domain.model.DeliveryModels.EventCreateInput;
import com.showpass.domain.model.DeliveryModels.EventStaffAssignment;
import com.showpass.domain.model.DeliveryModels.EventUpdateInput;
import com.showpass.domain.model.DeliveryModels.OrganizerEventSummary;
import com.showpass.domain.model.DeliveryModels.OrganizerProfile;
import com.showpass.domain.model.DeliveryModels.OrganizerVenueView;
import com.showpass.domain.model.DeliveryModels.PresaleStage;
import com.showpass.domain.model.DeliveryModels.ShowtimeCreateInput;
import com.showpass.domain.model.DeliveryModels.VenueCreateInput;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.GateStore;
import com.showpass.domain.port.ImageStorage;
import com.showpass.domain.port.OrganizerStore;
import com.showpass.domain.port.PresaleStore;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Application service for Organizer Studio operations with strict ownership and audit logging. */
@Service
public class OrganizerStudioService {

  private final Authorizer authorizer;
  private final OrganizerStore organizerStore;
  private final PresaleStore presaleStore;
  private final GateStore gateStore;
  private final ImageStorage imageStorage;
  private final AuditLogger auditLogger;

  public OrganizerStudioService(
      Authorizer authorizer,
      OrganizerStore organizerStore,
      PresaleStore presaleStore,
      GateStore gateStore,
      ImageStorage imageStorage,
      AuditLogger auditLogger) {
    this.authorizer = authorizer;
    this.organizerStore = organizerStore;
    this.presaleStore = presaleStore;
    this.gateStore = gateStore;
    this.imageStorage = imageStorage;
    this.auditLogger = auditLogger;
  }

  public OrganizerProfile getProfile() {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    return organizerStore.getOrCreateProfile(userId);
  }

  public OrganizerProfile updateProfile(String displayName, String supportEmail, String gstin) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    OrganizerProfile updated =
        organizerStore.upsertProfile(userId, displayName, supportEmail, gstin);
    auditLogger.log(
        userId,
        "ORGANIZER_PROFILE_UPDATED",
        "ORGANIZER_PROFILE",
        userId,
        Map.of("displayName", updated.displayName()),
        null);
    return updated;
  }

  public List<OrganizerVenueView> listVenues() {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    return organizerStore.listVenues();
  }

  public OrganizerVenueView createVenue(VenueCreateInput input) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    OrganizerVenueView created = organizerStore.createVenue(input);
    auditLogger.log(
        userId,
        "ORGANIZER_VENUE_CREATED",
        "VENUE",
        created.id(),
        Map.of("name", created.name(), "capacity", created.totalCapacity()),
        null);
    return created;
  }

  public List<OrganizerEventSummary> listEvents() {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    boolean isAdmin = authorizer.hasRole(Role.ADMIN);
    return organizerStore.listEvents(userId, isAdmin);
  }

  public UUID createEvent(EventCreateInput input) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    UUID eventId = organizerStore.createEvent(userId, input);
    auditLogger.log(
        userId,
        "ORGANIZER_EVENT_CREATED",
        "EVENT",
        eventId,
        Map.of("title", input.title(), "category", input.category().name()),
        null);
    return eventId;
  }

  public void updateEvent(UUID eventId, EventUpdateInput input) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    boolean isAdmin = authorizer.hasRole(Role.ADMIN);
    organizerStore.updateEvent(eventId, userId, isAdmin, input);
    auditLogger.log(
        userId,
        "ORGANIZER_EVENT_UPDATED",
        "EVENT",
        eventId,
        Map.of("status", input.status() == null ? "UNCHANGED" : input.status().name()),
        null);
  }

  public UUID createShowtime(UUID eventId, ShowtimeCreateInput input) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    boolean isAdmin = authorizer.hasRole(Role.ADMIN);
    UUID showtimeId = organizerStore.createShowtime(eventId, userId, isAdmin, input);
    auditLogger.log(
        userId,
        "ORGANIZER_SHOWTIME_CREATED",
        "SHOWTIME",
        showtimeId,
        Map.of("eventId", eventId.toString(), "venueId", input.venueId().toString()),
        null);
    return showtimeId;
  }

  public EventAnalytics getEventAnalytics(UUID eventId) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    boolean isAdmin = authorizer.hasRole(Role.ADMIN);
    return organizerStore.getEventAnalytics(eventId, userId, isAdmin);
  }

  public String exportEventCsv(UUID eventId) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    boolean isAdmin = authorizer.hasRole(Role.ADMIN);
    String csv = organizerStore.exportEventCsv(eventId, userId, isAdmin);
    auditLogger.log(
        userId, "ORGANIZER_CSV_EXPORTED", "EVENT", eventId, Map.of("bytes", csv.length()), null);
    return csv;
  }

  public String uploadPoster(String originalFilename, String contentType, byte[] bytes) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID userId = authorizer.requireCurrentUserId();
    String url = imageStorage.storePoster(originalFilename, contentType, bytes);
    auditLogger.log(userId, "ORGANIZER_POSTER_UPLOADED", "ASSET", null, Map.of("url", url), null);
    return url;
  }

  public List<PresaleStage> listPresales(UUID eventId) {
    assertEventOwnerOrAdmin(eventId);
    return presaleStore.listStagesForEvent(eventId);
  }

  public PresaleStage createPresale(
      UUID eventId,
      String name,
      String stageType,
      Instant startsAt,
      Instant endsAt,
      Integer ticketLimitOverride,
      List<String> codes,
      int maxUsesPerCode,
      int perUserLimit) {
    UUID actorId = assertEventOwnerOrAdmin(eventId);
    PresaleStage stage =
        presaleStore.createStage(
            eventId,
            name,
            stageType,
            startsAt,
            endsAt,
            ticketLimitOverride,
            codes,
            maxUsesPerCode,
            perUserLimit);
    auditLogger.log(
        actorId,
        "ORGANIZER_PRESALE_CREATED",
        "PRESALE_STAGE",
        stage.id(),
        Map.of("eventId", eventId.toString(), "name", stage.name()),
        null);
    return stage;
  }

  public List<EventStaffAssignment> listStaff(UUID eventId) {
    assertEventOwnerOrAdmin(eventId);
    return gateStore.listStaffForEvent(eventId);
  }

  public EventStaffAssignment assignStaff(UUID eventId, String email, String staffRole) {
    UUID actorId = assertEventOwnerOrAdmin(eventId);
    EventStaffAssignment assignment =
        gateStore.assignStaffByEmail(eventId, email, staffRole, actorId);
    auditLogger.log(
        actorId,
        "ORGANIZER_STAFF_ASSIGNED",
        "EVENT",
        eventId,
        Map.of("staffUserId", assignment.userId().toString(), "staffRole", assignment.staffRole()),
        null);
    return assignment;
  }

  public void removeStaff(UUID eventId, UUID staffUserId) {
    UUID actorId = assertEventOwnerOrAdmin(eventId);
    gateStore.removeStaff(eventId, staffUserId);
    auditLogger.log(
        actorId,
        "ORGANIZER_STAFF_REMOVED",
        "EVENT",
        eventId,
        Map.of("staffUserId", staffUserId.toString()),
        null);
  }

  private UUID assertEventOwnerOrAdmin(UUID eventId) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    UUID actorId = authorizer.requireCurrentUserId();
    UUID ownerId =
        organizerStore
            .findEventOwner(eventId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Event not found."));
    if (!authorizer.hasRole(Role.ADMIN) && !ownerId.equals(actorId)) {
      throw new DomainException(
          ErrorCode.FORBIDDEN, "You do not have permission to manage this event.");
    }
    return actorId;
  }
}
