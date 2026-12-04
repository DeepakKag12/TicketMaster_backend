package com.showpass.domain.vo;

import java.util.Objects;

/**
 * Immutable monetary value represented in integer minor units (e.g., paise for INR). Floating-point
 * arithmetic is intentionally disallowed to prevent rounding drift.
 */
public record Money(long minorUnits, String currency) {

  public Money {
    if (currency == null || currency.isBlank()) {
      throw new IllegalArgumentException("Currency must not be blank");
    }
    currency = currency.trim().toUpperCase();
  }

  public static Money ofMinorUnits(long minorUnits, String currency) {
    return new Money(minorUnits, currency);
  }

  public static Money paise(long paise) {
    return new Money(paise, "INR");
  }

  public static Money rupees(long rupees) {
    return new Money(Math.multiplyExact(rupees, 100L), "INR");
  }

  public Money add(Money other) {
    requireSameCurrency(other);
    return new Money(Math.addExact(this.minorUnits, other.minorUnits), this.currency);
  }

  public Money subtract(Money other) {
    requireSameCurrency(other);
    return new Money(Math.subtractExact(this.minorUnits, other.minorUnits), this.currency);
  }

  public Money multiply(int quantity) {
    if (quantity < 0) {
      throw new IllegalArgumentException("Quantity must not be negative");
    }
    return new Money(Math.multiplyExact(this.minorUnits, quantity), this.currency);
  }

  public boolean isNegative() {
    return minorUnits < 0;
  }

  private void requireSameCurrency(Money other) {
    Objects.requireNonNull(other, "Money operand must not be null");
    if (!this.currency.equals(other.currency)) {
      throw new IllegalArgumentException(
          "Currency mismatch: " + this.currency + " vs " + other.currency);
    }
  }
}
