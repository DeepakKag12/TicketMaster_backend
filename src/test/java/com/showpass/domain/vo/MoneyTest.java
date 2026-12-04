package com.showpass.domain.vo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyTest {

  @Test
  void arithmeticUsesExactMinorUnits() {
    Money price = Money.rupees(499);
    Money fee = Money.paise(4990);

    Money total = price.add(fee).multiply(2);

    assertThat(total.minorUnits()).isEqualTo(109780L);
    assertThat(total.currency()).isEqualTo("INR");
  }

  @Test
  void rejectsMixedCurrencyOperations() {
    Money inr = Money.rupees(100);
    Money usd = Money.ofMinorUnits(1000, "USD");

    assertThatThrownBy(() -> inr.add(usd)).isInstanceOf(IllegalArgumentException.class);
  }
}
