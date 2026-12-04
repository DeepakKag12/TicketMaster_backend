package com.showpass.application.dto.auth;

import java.util.UUID;

public record RegisterUserCommand(
    String fullName,
    String email,
    String password,
    String phone,
    UUID savedCityId,
    String clientIp) {}
