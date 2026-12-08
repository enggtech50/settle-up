package com.techengg.settleup.common.utility.currency;

import com.techengg.settleup.common.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrencyRulesTest {

  @Test
  void parsesUsingCurrencyMinorUnits() {
    assertThat(CurrencyRules.parseToMinor("5000", "INR")).isEqualTo(500_000);
    assertThat(CurrencyRules.parseToMinor("12.5", "INR")).isEqualTo(1_250);
    assertThat(CurrencyRules.parseToMinor("1500", "JPY")).isEqualTo(1_500);
    assertThat(CurrencyRules.parseToMinor("1.234", "KWD")).isEqualTo(1_234);
  }

  @Test
  void rejectsExcessPrecisionAndGarbage() {
    assertThatThrownBy(() -> CurrencyRules.parseToMinor("1.005", "INR")).isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> CurrencyRules.parseToMinor("1.5", "JPY")).isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> CurrencyRules.parseToMinor("abc", "INR")).isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> CurrencyRules.parseToMinor("1e30", "INR")).isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> CurrencyRules.normalize("XYZ")).isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> CurrencyRules.normalize("XAU")).isInstanceOf(ValidationException.class);
  }

  @Test
  void normalizesCase() {
    assertThat(CurrencyRules.normalize(" usd ")).isEqualTo("USD");
  }

  @Test
  void convertsWithHalfEvenRounding() {
    // $10.00 at 83.125 INR/USD = ₹831.25
    assertThat(CurrencyRules.convert(1_000, "USD", new BigDecimal("83.125"), "INR")).isEqualTo(83_125);
    // 0.005 rounds to even: $0.01 * 0.5 = 0.005 → 0.00 (half-even)
    assertThat(CurrencyRules.convert(1, "USD", new BigDecimal("0.5"), "EUR")).isZero();
    assertThat(CurrencyRules.convert(3, "USD", new BigDecimal("0.5"), "EUR")).isEqualTo(2);
    // JPY has no minor unit
    assertThat(CurrencyRules.convert(10_000, "USD", new BigDecimal("150"), "JPY")).isEqualTo(15_000);
  }

  @Test
  void rejectsNonPositiveRate() {
    assertThatThrownBy(() -> CurrencyRules.convert(100, "USD", BigDecimal.ZERO, "INR"))
      .isInstanceOf(ValidationException.class);
  }
}
