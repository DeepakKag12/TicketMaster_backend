package com.showpass.domain.exception;

/** Stable machine-readable error codes returned inside RFC 7807 ProblemDetail payloads. */
public enum ErrorCode {
  VALIDATION_ERROR(400, "Validation Failed"),
  MALFORMED_REQUEST(400, "Malformed Request"),
  INVALID_CREDENTIALS(401, "Invalid Credentials"),
  UNAUTHORIZED(401, "Unauthorized"),
  TOKEN_EXPIRED(401, "Token Expired"),
  TOKEN_REUSE_DETECTED(401, "Token Reuse Detected"),
  FORBIDDEN(403, "Forbidden"),
  RESOURCE_NOT_FOUND(404, "Resource Not Found"),
  CONFLICT(409, "Conflict"),
  SEAT_NOT_AVAILABLE(409, "Seat Not Available"),
  SEAT_TAKEN(409, "Seat Already Held or Sold"),
  NO_CONTIGUOUS_SEATS(409, "No Contiguous Seats Available"),
  GA_SOLD_OUT(409, "General Admission Sold Out"),
  HOLD_EXPIRED(410, "Seat Hold Expired"),
  IDEMPOTENCY_CONFLICT(422, "Idempotency Payload Mismatch"),
  IDEMPOTENCY_KEY_REQUIRED(400, "Idempotency Key Required"),
  TICKET_LIMIT_EXCEEDED(422, "Ticket Limit Exceeded"),
  SHOWTIME_NOT_ON_SALE(422, "Showtime Not On Sale"),
  BUSINESS_RULE_VIOLATION(422, "Business Rule Violation"),
  RATE_LIMITED(429, "Too Many Requests"),
  SERVICE_UNAVAILABLE(503, "Service Unavailable"),
  INTERNAL_ERROR(500, "Internal Server Error");

  private final int httpStatus;
  private final String defaultTitle;

  ErrorCode(int httpStatus, String defaultTitle) {
    this.httpStatus = httpStatus;
    this.defaultTitle = defaultTitle;
  }

  public int httpStatus() {
    return httpStatus;
  }

  public String defaultTitle() {
    return defaultTitle;
  }
}
