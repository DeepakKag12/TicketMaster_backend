package com.showpass.application.dto.auth;

import com.showpass.domain.model.UserAccount;

/** Outcome returned by login, registration, and token rotation use cases. */
public record AuthSessionResult(
    String accessToken,
    long expiresInSeconds,
    String rawRefreshToken,
    long refreshTtlSeconds,
    boolean keepMeSignedIn,
    UserAccount user) {}
