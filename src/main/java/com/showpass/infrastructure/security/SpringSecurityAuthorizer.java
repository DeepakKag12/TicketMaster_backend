package com.showpass.infrastructure.security;

import com.showpass.domain.exception.ForbiddenException;
import com.showpass.domain.exception.UnauthorizedException;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.Authorizer;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Spring Security implementation of the domain Authorizer port. */
@Component
public class SpringSecurityAuthorizer implements Authorizer {

  @Override
  public Optional<AuthenticatedPrincipal> currentPrincipal() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || !(authentication.getPrincipal() instanceof AuthenticatedPrincipal principal)) {
      return Optional.empty();
    }
    return Optional.of(principal);
  }

  @Override
  public UUID requireCurrentUserId() {
    return currentPrincipal()
        .map(AuthenticatedPrincipal::userId)
        .orElseThrow(() -> new UnauthorizedException("Authentication is required."));
  }

  @Override
  public boolean hasRole(Role... allowedRoles) {
    return currentPrincipal()
        .map(p -> Arrays.asList(allowedRoles).contains(p.role()))
        .orElse(false);
  }

  @Override
  public void requireRole(Role... allowedRoles) {
    AuthenticatedPrincipal principal =
        currentPrincipal()
            .orElseThrow(() -> new UnauthorizedException("Authentication is required."));
    if (!Arrays.asList(allowedRoles).contains(principal.role())) {
      throw new ForbiddenException("You do not have permission for this operation.");
    }
  }

  @Override
  public void requireOwnershipOrAdmin(UUID resourceOwnerId) {
    AuthenticatedPrincipal principal =
        currentPrincipal()
            .orElseThrow(() -> new UnauthorizedException("Authentication is required."));
    if (principal.role() == Role.ADMIN) {
      return;
    }
    if (!principal.userId().equals(resourceOwnerId)) {
      throw new ForbiddenException("You do not own this resource.");
    }
  }
}
