package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.delivery.AdminGovernanceService;
import com.showpass.domain.model.DeliveryModels.AdminEventRow;
import com.showpass.domain.model.DeliveryModels.AdminOrganizerRow;
import com.showpass.domain.model.DeliveryModels.AdminOverview;
import com.showpass.domain.model.DeliveryModels.AuditLogRow;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Platform Admin endpoints for organizer approval, event moderation, and audit trail review. */
@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Platform governance, moderation, and audit logs")
public class AdminController {

  public record UpdateStatusRequest(@NotBlank String status) {}

  private final AdminGovernanceService adminService;

  public AdminController(AdminGovernanceService adminService) {
    this.adminService = adminService;
  }

  @GetMapping("/overview")
  @Operation(summary = "Platform KPI overview for Admin Console")
  public ResponseEntity<AdminOverview> getOverview() {
    return ResponseEntity.ok(adminService.getOverview());
  }

  @GetMapping("/organizers")
  @Operation(summary = "List organizer accounts and verification statuses")
  public ResponseEntity<List<AdminOrganizerRow>> listOrganizers() {
    return ResponseEntity.ok(adminService.listOrganizers());
  }

  @PatchMapping("/organizers/{userId}/status")
  @Operation(summary = "Approve or suspend an organizer profile")
  public ResponseEntity<Void> updateOrganizerStatus(
      @PathVariable UUID userId, @Valid @RequestBody UpdateStatusRequest req) {
    adminService.updateOrganizerStatus(userId, req.status());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/events")
  @Operation(summary = "List events for platform moderation")
  public ResponseEntity<List<AdminEventRow>> listEvents() {
    return ResponseEntity.ok(adminService.listEvents());
  }

  @PatchMapping("/events/{eventId}/moderation")
  @Operation(summary = "Suspend or restore an event")
  public ResponseEntity<Void> updateEventModeration(
      @PathVariable UUID eventId, @Valid @RequestBody UpdateStatusRequest req) {
    adminService.updateEventModeration(eventId, req.status());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/audit-logs")
  @Operation(summary = "Inspect recent security and administrative audit logs")
  public ResponseEntity<List<AuditLogRow>> listAuditLogs(
      @RequestParam(required = false) String action, @RequestParam(defaultValue = "50") int limit) {
    return ResponseEntity.ok(adminService.listAuditLogs(action, limit));
  }
}
