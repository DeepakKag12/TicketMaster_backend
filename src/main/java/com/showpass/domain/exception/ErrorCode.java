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
  QUEUE_ADMISSION_REQUIRED(403, "Queue Admission Required"),
  PROMO_INVALID(422, "Invalid Promo Code"),
  PROMO_EXPIRED(422, "Promo Code Expired"),
  PROMO_EXHAUSTED(422, "Promo Code Limit Reached"),
  PROMO_USER_LIMIT_REACHED(422, "Promo Code Already Used"),
  PROMO_NOT_APPLICABLE(422, "Promo Code Not Applicable"),
  PROMO_MIN_ORDER_NOT_MET(422, "Promo Minimum Order Not Met"),
  PAYMENT_FAILED(402, "Payment Failed"),
  REFUND_WINDOW_CLOSED(422, "Refund Window Closed"),
  RESALE_PRICE_CAP_EXCEEDED(422, "Resale Price Cap Exceeded"),
  TRANSFER_EXPIRED(410, "Transfer Invite Expired"),
  PRESALE_REQUIRED(403, "Presale Code Required"),
  PRESALE_CODE_INVALID(422, "Invalid Presale Code"),
  PRESALE_CODE_EXHAUSTED(422, "Presale Code Exhausted"),
  ON_SALE_NOT_STARTED(409, "On-Sale Not Started"),
  ORGANIZER_SUSPENDED(403, "Organizer Suspended"),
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
