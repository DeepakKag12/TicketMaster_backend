package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.delivery.OrganizerStudioService;
import com.showpass.domain.model.DeliveryModels.EventAnalytics;
import com.showpass.domain.model.DeliveryModels.EventCreateInput;
import com.showpass.domain.model.DeliveryModels.EventStaffAssignment;
import com.showpass.domain.model.DeliveryModels.EventUpdateInput;
import com.showpass.domain.model.DeliveryModels.OrganizerEventSummary;
import com.showpass.domain.model.DeliveryModels.OrganizerProfile;
import com.showpass.domain.model.DeliveryModels.OrganizerVenueView;
import com.showpass.domain.model.DeliveryModels.PresaleStage;
import com.showpass.domain.model.DeliveryModels.SectionCreateInput;
import com.showpass.domain.model.DeliveryModels.ShowtimeCreateInput;
import com.showpass.domain.model.DeliveryModels.VenueCreateInput;
import com.showpass.domain.model.EventCategory;
import com.showpass.domain.model.EventStatus;
import com.showpass.domain.model.SectionKind;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Organizer Studio REST API for managing venues, events, showtimes, presales, staff, and reports.
 */
@RestController
@RequestMapping("/api/v1/organizer")
@Tag(name = "Organizer", description = "Organizer Studio management and analytics")
public class OrganizerController {

  public record UpdateProfileRequest(
      @NotBlank String displayName, @NotBlank @Email String supportEmail, String gstin) {}

  public record SectionRequest(
      @NotBlank String name,
      @NotNull SectionKind kind,
      @Min(0) int rows,
      @Min(0) int seatsPerRow,
      @Min(0) int gaCapacity,
      @Min(10000) long defaultPriceMinor,
      String colorHex) {}

  public record CreateVenueRequest(
      @NotNull UUID cityId,
      @NotBlank String name,
      @NotBlank String address,
      double latitude,
      double longitude,
      String timezone,
      String parkingInfo,
      String accessibilityInfo,
      @NotEmpty @Valid List<SectionRequest> sections) {}

  public record CreateEventRequest(
      @NotBlank String title,
      @NotBlank String description,
      @NotNull EventCategory category,
      @NotBlank String genre,
      @NotBlank String language,
      @Min(15) int durationMins,
      String ageRating,
      String posterUrl,
      String bannerUrl,
      boolean highDemand,
      @Min(1) int ticketLimitPerOrder,
      Instant onSaleAt,
      String info,
      String pleaseNote,
      String accessibilityInfo) {}

  public record UpdateEventRequest(
      String title,
      String description,
      String posterUrl,
      String bannerUrl,
      Boolean highDemand,
      Integer ticketLimitPerOrder,
      Instant onSaleAt,
      EventStatus status,
      String info,
      String pleaseNote) {}

  public record CreateShowtimeRequest(
      @NotNull UUID venueId,
      @NotNull Instant startsAt,
      Instant endsAt,
      Instant doorsOpenAt,
      @Min(0) long basePriceMinor,
      String formatTag,
      String languageTag) {}

  public record CreatePresaleRequest(
      @NotBlank String name,
      @NotBlank String stageType,
      @NotNull Instant startsAt,
      @NotNull Instant endsAt,
      Integer ticketLimitOverride,
      List<String> codes,
      @Min(1) int maxUsesPerCode,
      @Min(1) int perUserLimit) {}

  public record AssignStaffRequest(@NotBlank @Email String email, String staffRole) {}

  private final OrganizerStudioService service;

  public OrganizerController(OrganizerStudioService service) {
    this.service = service;
  }

  @GetMapping("/profile")
  @Operation(summary = "Get or initialize current organizer profile")
  public ResponseEntity<OrganizerProfile> getProfile() {
    return ResponseEntity.ok(service.getProfile());
  }

  @PutMapping("/profile")
  @Operation(summary = "Update organizer profile")
  public ResponseEntity<OrganizerProfile> updateProfile(
      @Valid @RequestBody UpdateProfileRequest req) {
    return ResponseEntity.ok(
        service.updateProfile(req.displayName(), req.supportEmail(), req.gstin()));
  }

  @GetMapping("/venues")
  @Operation(summary = "List venues available for showtime scheduling")
  public ResponseEntity<List<OrganizerVenueView>> listVenues() {
    return ResponseEntity.ok(service.listVenues());
  }

  @PostMapping("/venues")
  @Operation(summary = "Create a venue with sections and physical seats")
  public ResponseEntity<OrganizerVenueView> createVenue(
      @Valid @RequestBody CreateVenueRequest req) {
    List<SectionCreateInput> sections =
        req.sections().stream()
            .map(
                s ->
                    new SectionCreateInput(
                        s.name(),
                        s.kind(),
                        s.rows(),
                        s.seatsPerRow(),
                        s.gaCapacity(),
                        s.defaultPriceMinor(),
                        s.colorHex()))
            .toList();
    OrganizerVenueView created =
        service.createVenue(
            new VenueCreateInput(
                req.cityId(),
                req.name(),
                req.address(),
                req.latitude(),
                req.longitude(),
                req.timezone(),
                req.parkingInfo(),
                req.accessibilityInfo(),
                sections));
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @GetMapping("/events")
  @Operation(summary = "List organizer's own events")
  public ResponseEntity<List<OrganizerEventSummary>> listEvents() {
    return ResponseEntity.ok(service.listEvents());
  }

  @PostMapping("/events")
  @Operation(summary = "Create a new event")
  public ResponseEntity<Map<String, UUID>> createEvent(@Valid @RequestBody CreateEventRequest req) {
    UUID id =
        service.createEvent(
            new EventCreateInput(
                req.title(),
                req.description(),
                req.category(),
                req.genre(),
                req.language(),
                req.durationMins(),
                req.ageRating(),
                req.posterUrl(),
                req.bannerUrl(),
                req.highDemand(),
                req.ticketLimitPerOrder(),
                req.onSaleAt(),
                req.info(),
                req.pleaseNote(),
                req.accessibilityInfo()));
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
  }

  @PatchMapping("/events/{eventId}")
  @Operation(summary = "Update an existing event")
  public ResponseEntity<Void> updateEvent(
      @PathVariable UUID eventId, @RequestBody UpdateEventRequest req) {
    service.updateEvent(
        eventId,
        new EventUpdateInput(
            req.title(),
            req.description(),
            req.posterUrl(),
            req.bannerUrl(),
            req.highDemand(),
            req.ticketLimitPerOrder(),
            req.onSaleAt(),
            req.status(),
            req.info(),
            req.pleaseNote()));
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/events/{eventId}/showtimes")
  @Operation(summary = "Schedule a showtime and materialize show_seats")
  public ResponseEntity<Map<String, UUID>> createShowtime(
      @PathVariable UUID eventId, @Valid @RequestBody CreateShowtimeRequest req) {
    UUID showtimeId =
        service.createShowtime(
            eventId,
            new ShowtimeCreateInput(
                req.venueId(),
                req.startsAt(),
                req.endsAt(),
                req.doorsOpenAt(),
                req.basePriceMinor(),
                req.formatTag(),
                req.languageTag()));
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", showtimeId));
  }

  @GetMapping("/events/{eventId}/analytics")
  @Operation(summary = "Get real-time sales, capacity, and check-in analytics for an event")
  public ResponseEntity<EventAnalytics> getAnalytics(@PathVariable UUID eventId) {
    return ResponseEntity.ok(service.getEventAnalytics(eventId));
  }

  @GetMapping("/events/{eventId}/export.csv")
  @Operation(summary = "Export attendee and ticket report as CSV")
  public ResponseEntity<byte[]> exportCsv(@PathVariable UUID eventId) {
    String csv = service.exportEventCsv(eventId);
    return ResponseEntity.ok()
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"event-" + eventId + "-report.csv\"")
        .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
        .body(csv.getBytes(StandardCharsets.UTF_8));
  }

  @PostMapping(value = "/uploads/poster", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(summary = "Upload a poster image via ImageStorage")
  public ResponseEntity<Map<String, String>> uploadPoster(@RequestParam("file") MultipartFile file)
      throws IOException {
    String url =
        service.uploadPoster(file.getOriginalFilename(), file.getContentType(), file.getBytes());
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("url", url));
  }

  @GetMapping("/events/{eventId}/presales")
  @Operation(summary = "List presale stages and codes for an event")
  public ResponseEntity<List<PresaleStage>> listPresales(@PathVariable UUID eventId) {
    return ResponseEntity.ok(service.listPresales(eventId));
  }

  @PostMapping("/events/{eventId}/presales")
  @Operation(summary = "Create a presale stage with access codes")
  public ResponseEntity<PresaleStage> createPresale(
      @PathVariable UUID eventId, @Valid @RequestBody CreatePresaleRequest req) {
    PresaleStage stage =
        service.createPresale(
            eventId,
            req.name(),
            req.stageType(),
            req.startsAt(),
            req.endsAt(),
            req.ticketLimitOverride(),
            req.codes(),
            req.maxUsesPerCode(),
            req.perUserLimit());
    return ResponseEntity.status(HttpStatus.CREATED).body(stage);
  }

  @GetMapping("/events/{eventId}/staff")
  @Operation(summary = "List assigned gate scanner staff for an event")
  public ResponseEntity<List<EventStaffAssignment>> listStaff(@PathVariable UUID eventId) {
    return ResponseEntity.ok(service.listStaff(eventId));
  }

  @PostMapping("/events/{eventId}/staff")
  @Operation(summary = "Assign a user by email as gate scanner staff for an event")
  public ResponseEntity<EventStaffAssignment> assignStaff(
      @PathVariable UUID eventId, @Valid @RequestBody AssignStaffRequest req) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(service.assignStaff(eventId, req.email(), req.staffRole()));
  }

  @DeleteMapping("/events/{eventId}/staff/{userId}")
  @Operation(summary = "Remove a gate scanner assignment from an event")
  public ResponseEntity<Void> removeStaff(@PathVariable UUID eventId, @PathVariable UUID userId) {
    service.removeStaff(eventId, userId);
    return ResponseEntity.noContent().build();
  }
}
