package com.techengg.settleup.common.utility.currency;

import com.techengg.settleup.common.exception.ValidationException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Currency-aware conversion between decimal strings and integer minor units.
 * Minor-unit exponents come from ISO 4217 (via {@link Currency}); e.g. INR=2 (paise), JPY=0, KWD=3.
 */
public final class CurrencyRules {

  /** Largest absolute amount accepted for a single record (10^13 minor units, ~₹100 billion). */
  public static final long MAX_ABS_MINOR = 10_000_000_000_000L;

  private static final Pattern CODE = Pattern.compile("^[A-Z]{3}$");
  private static final Set<String> UNSUPPORTED = Set.of("XXX", "XTS", "XAU", "XAG", "XPT", "XPD");

  private CurrencyRules() {
  }

  public static String normalize(String code) {
    if (code == null) {
      throw new ValidationException("currency", "Currency is required");
    }
    String upper = code.trim().toUpperCase(Locale.ROOT);
    if (!CODE.matcher(upper).matches() || UNSUPPORTED.contains(upper)) {
      throw new ValidationException("currency", "Unsupported currency code: " + code);
    }
    try {
      Currency currency = Currency.getInstance(upper);
      if (currency.getDefaultFractionDigits() < 0) {
        throw new ValidationException("currency", "Unsupported currency code: " + code);
      }
    } catch (IllegalArgumentException e) {
      throw new ValidationException("currency", "Unknown currency code: " + code);
    }
    return upper;
  }

  public static int minorDigits(String currency) {
    return Currency.getInstance(normalize(currency)).getDefaultFractionDigits();
  }

  /** Parses "1234.5" into minor units, rejecting more precision than the currency supports. */
  public static long parseToMinor(String decimal, String currency) {
    if (decimal == null || decimal.isBlank()) {
      throw new ValidationException("amount", "Amount is required");
    }
    BigDecimal value;
    try {
      value = new BigDecimal(decimal.trim());
    } catch (NumberFormatException e) {
      throw new ValidationException("amount", "Amount is not a valid number");
    }
    return toMinor(value, currency);
  }

  public static long toMinor(BigDecimal value, String currency) {
    int digits = minorDigits(currency);
    if (value.stripTrailingZeros().scale() > digits) {
      throw new ValidationException("amount", "Amount has more than " + digits + " decimal places for " + currency);
    }
    BigDecimal minor = value.movePointRight(digits).setScale(0, RoundingMode.UNNECESSARY);
    try {
      long result = minor.longValueExact();
      checkRange(result);
      return result;
    } catch (ArithmeticException e) {
      throw new ValidationException("amount", "Amount is out of range");
    }
  }

  public static BigDecimal toDecimal(long minor, String currency) {
    return BigDecimal.valueOf(minor, minorDigits(currency));
  }

  public static void checkRange(long minor) {
    if (Math.abs(minor) > MAX_ABS_MINOR) {
      throw new ValidationException("amount", "Amount is out of range");
    }
  }

  /**
   * Converts an amount from one currency into another with an explicit rate (target units per one source unit).
   * Rounds HALF_EVEN to the target currency's minor unit. Used only at entry time; the original amount and
   * rate are persisted alongside the converted value.
   */
  public static long convert(long sourceMinor, String sourceCurrency, BigDecimal rate, String targetCurrency) {
    if (rate == null || rate.signum() <= 0) {
      throw new ValidationException("exchangeRate", "Exchange rate must be positive");
    }
    if (rate.scale() > 10 || rate.precision() > 20) {
      throw new ValidationException("exchangeRate", "Exchange rate has too much precision");
    }
    BigDecimal source = toDecimal(sourceMinor, sourceCurrency);
    BigDecimal target = source.multiply(rate).setScale(minorDigits(targetCurrency), RoundingMode.HALF_EVEN);
    long result = target.movePointRight(minorDigits(targetCurrency)).longValueExact();
    checkRange(result);
    return result;
  }
}
