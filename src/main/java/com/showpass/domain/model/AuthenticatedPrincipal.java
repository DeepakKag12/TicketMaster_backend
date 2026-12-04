package com.showpass.domain.model;

import java.util.UUID;

/** Minimal identity extracted from a validated JWT access token. */
public record AuthenticatedPrincipal(UUID userId, String email, Role role) {}
