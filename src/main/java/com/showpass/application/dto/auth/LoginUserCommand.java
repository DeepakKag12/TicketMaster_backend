package com.showpass.application.dto.auth;

import com.showpass.domain.model.AuthMethod;

public record LoginUserCommand(
    AuthMethod method,
    String email,
    String password,
    String idToken,
    String authorizationCode,
    boolean keepMeSignedIn,
    String clientIp) {}
