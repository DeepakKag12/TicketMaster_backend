package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.auth.RoleSummaryUseCase;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.RoleAreaSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Role-gated organizer and admin overview endpoints verifying RBAC enforcement. */
@RestController
@RequestMapping("/api/v1")
@SecurityRequirement(name = "bearerAuth")
public class RoleShowcaseController {

  private final RoleSummaryUseCase roleSummaryUseCase;

  public RoleShowcaseController(RoleSummaryUseCase roleSummaryUseCase) {
    this.roleSummaryUseCase = roleSummaryUseCase;
  }

  @GetMapping("/organizer/summary")
  @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
  @Operation(
      summary = "Organizer studio overview",
      tags = {"Organizer"})
  public ResponseEntity<RoleAreaSummaryResponse> organizerSummary() {
    var summary = roleSummaryUseCase.getOrganizerSummary(0L);
    return ResponseEntity.ok(
        new RoleAreaSummaryResponse(
            summary.area(), summary.role(), summary.message(), summary.managedEventCount()));
  }

  @GetMapping("/admin/overview")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(
      summary = "Platform admin overview",
      tags = {"Admin"})
  public ResponseEntity<RoleAreaSummaryResponse> adminOverview() {
    var summary = roleSummaryUseCase.getAdminOverview(0L);
    return ResponseEntity.ok(
        new RoleAreaSummaryResponse(
            summary.area(), summary.role(), summary.message(), summary.managedEventCount()));
  }
}
