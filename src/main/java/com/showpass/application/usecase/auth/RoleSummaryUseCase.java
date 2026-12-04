package com.showpass.application.usecase.auth;

import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.Authorizer;
import org.springframework.stereotype.Service;

/** Role-gated summary use case verifying organizer and admin boundaries. */
@Service
public class RoleSummaryUseCase {

  private final Authorizer authorizer;

  public RoleSummaryUseCase(Authorizer authorizer) {
    this.authorizer = authorizer;
  }

  public RoleSummary getOrganizerSummary(long organizerEventCount) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    AuthenticatedPrincipal principal = authorizer.currentPrincipal().orElseThrow();
    return new RoleSummary(
        "ORGANIZER_STUDIO",
        principal.role(),
        "Organizer workspace access verified.",
        organizerEventCount);
  }

  public RoleSummary getAdminOverview(long totalEventCount) {
    authorizer.requireRole(Role.ADMIN);
    AuthenticatedPrincipal principal = authorizer.currentPrincipal().orElseThrow();
    return new RoleSummary(
        "ADMIN_CONSOLE",
        principal.role(),
        "Platform administrator console access verified.",
        totalEventCount);
  }

  public record RoleSummary(String area, Role role, String message, long managedEventCount) {}
}
