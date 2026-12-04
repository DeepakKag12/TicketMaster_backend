package com.showpass.domain.port;

import java.time.Duration;

/** Distributed sliding/window rate limiter port. */
public interface RateLimiter {

  RateLimitResult checkAndConsume(String bucketKey, int maxRequests, Duration window);

  void reset(String bucketKey);

  record RateLimitResult(boolean allowed, long remaining, long retryAfterSeconds) {}
}
