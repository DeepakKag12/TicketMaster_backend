package com.showpass.infrastructure.ratelimit;

/** Key dimension for declarative @RateLimit annotations. */
public enum RateLimitKeyType {
  USER_OR_IP,
  IP,
  USER
}
