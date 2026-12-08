package com.techengg.settleup.common.utility;

/**
 * SPI for the "download my data" export: each module contributes the personal data it owns for a user.
 * Implementations must return only data the user is entitled to see.
 */
public interface PersonalDataContributor {

  /** Section name in the export document, e.g. "transactions". */
  String section();

  /** A JSON-serialisable value (records, lists, maps). */
  Object exportFor(String userId);
}
