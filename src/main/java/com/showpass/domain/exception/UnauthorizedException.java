package com.showpass.domain.exception;

/** Raised when authentication is missing, invalid, or expired. */
public class UnauthorizedException extends DomainException {

  public UnauthorizedException(ErrorCode errorCode, String message) {
    super(errorCode, message);
  }

  public UnauthorizedException(String message) {
    super(ErrorCode.UNAUTHORIZED, message);
  }
}
