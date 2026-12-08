package com.techengg.settleup.common.utility;

import com.techengg.settleup.common.exception.ValidationException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/**
 * Accounting dates are stored as ISO "yyyy-MM-dd" strings (the user's local calendar date). This keeps
 * month/year grouping timezone-independent and lets range queries use plain string comparison.
 */
public final class DateRanges {

  public static final int MAX_RANGE_DAYS = 366 * 5;

  private DateRanges() {
  }

  public record Range(LocalDate from, LocalDate to) {
    public String fromKey() {
      return from.toString();
    }

    public String toKey() {
      return to.toString();
    }
  }

  public static Range of(LocalDate from, LocalDate to) {
    if (from == null || to == null) {
      throw new ValidationException("from", "Both from and to dates are required");
    }
    if (to.isBefore(from)) {
      throw new ValidationException("to", "'to' must not be before 'from'");
    }
    if (from.plusDays(MAX_RANGE_DAYS).isBefore(to)) {
      throw new ValidationException("to", "Date range is too large (max 5 years)");
    }
    return new Range(from, to);
  }

  public static Range month(YearMonth month) {
    return new Range(month.atDay(1), month.atEndOfMonth());
  }

  public static YearMonth parseMonth(String value) {
    try {
      return YearMonth.parse(value);
    } catch (DateTimeParseException | NullPointerException e) {
      throw new ValidationException("month", "Month must be in yyyy-MM format");
    }
  }
}
