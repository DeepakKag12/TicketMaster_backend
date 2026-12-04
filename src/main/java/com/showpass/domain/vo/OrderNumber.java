package com.showpass.domain.vo;

import java.util.regex.Pattern;

/** Value object representing a human-readable unique booking order reference. */
public record OrderNumber(String value) {

  private static final Pattern FORMAT = Pattern.compile("^SP-[A-Z0-9]{6,16}$");

  public OrderNumber {
    if (value == null || !FORMAT.matcher(value).matches()) {
      throw new IllegalArgumentException("Invalid order number format: " + value);
    }
  }
}
