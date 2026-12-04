package com.showpass.application.policy;

/** Pure application auth policy settings decoupled from infrastructure properties. */
public record AuthSettings(
    long refreshExpiryMs,
    long sessionRefreshExpiryMs,
    String frontendBaseUrl,
    int loginRateLimitWindowSeconds,
    int loginRateLimitMaxAttempts) {}
