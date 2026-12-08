package com.techengg.settleup.common.utility.mongo;

import java.util.regex.Pattern;

public final class MongoText {

  private MongoText() {
  }

  /** Escapes user text for use in a case-insensitive "contains" regex (prevents regex injection/ReDoS). */
  public static String containsPattern(String text) {
    return Pattern.quote(text.trim());
  }
}
