package com.showpass.domain.port;

import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import java.util.Optional;
import java.util.UUID;

/** Port exposing authenticated caller identity, role checks, and ownership enforcement. */
public interface Authorizer {

  Optional<AuthenticatedPrincipal> currentPrincipal();

  UUID requireCurrentUserId();

  boolean hasRole(Role... allowedRoles);

  void requireRole(Role... allowedRoles);

  void requireOwnershipOrAdmin(UUID resourceOwnerId);
}
