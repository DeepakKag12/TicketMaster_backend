package com.showpass.application.dto.auth;

import java.util.UUID;

public record UpdateProfileCommand(String fullName, String phone, UUID savedCityId) {}
