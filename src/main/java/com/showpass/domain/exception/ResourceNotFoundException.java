package com.showpass.domain.exception;

/** Raised when a requested entity does not exist or is invisible to the caller. */
public class ResourceNotFoundException extends DomainException {

  public ResourceNotFoundException(String message) {
    super(ErrorCode.RESOURCE_NOT_FOUND, message);
  }
}
