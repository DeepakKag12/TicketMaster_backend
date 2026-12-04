package com.showpass.domain.exception;

/** Raised when a caller exceeds configured request or login attempt limits. */
public class RateLimitExceededException extends DomainException {

  private final long retryAfterSeconds;

  public RateLimitExceededException(String message, long retryAfterSeconds) {
    super(ErrorCode.RATE_LIMITED, message);
    this.retryAfterSeconds = retryAfterSeconds;
  }

  public long retryAfterSeconds() {
    return retryAfterSeconds;
  }
}
