package com.showpass.domain.exception;

/** Raised when an authenticated caller lacks permission for an action or resource. */
public class ForbiddenException extends DomainException {

  public ForbiddenException(String message) {
    super(ErrorCode.FORBIDDEN, message);
  }
}
