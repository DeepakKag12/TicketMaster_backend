package com.showpass.domain.exception;

/** Raised when a domain invariant or ticket limit policy is violated. */
public class BusinessRuleException extends DomainException {

  public BusinessRuleException(ErrorCode errorCode, String message) {
    super(errorCode, message);
  }

  public BusinessRuleException(String message) {
    super(ErrorCode.BUSINESS_RULE_VIOLATION, message);
  }
}
