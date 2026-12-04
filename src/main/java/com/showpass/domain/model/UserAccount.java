package com.showpass.domain.model;

import java.time.Instant;
import java.util.UUID;

/** Domain representation of an authenticated or registered user account. */
public record UserAccount(
    UUID id,
    String fullName,
    String email,
    String passwordHash,
    String phone,
    Role role,
    UUID savedCityId,
    String savedCitySlug,
    String savedCityName,
    Instant createdAt) {}
