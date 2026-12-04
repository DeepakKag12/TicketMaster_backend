package com.showpass.domain.exception;

/** Raised when an operation violates current state or uniqueness constraints. */
public class ConflictException extends DomainException {

  public ConflictException(ErrorCode errorCode, String message) {
    super(errorCode, message);
  }

  public ConflictException(String message) {
    super(ErrorCode.CONFLICT, message);
  }
}
