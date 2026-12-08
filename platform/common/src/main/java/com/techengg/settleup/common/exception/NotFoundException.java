package com.techengg.settleup.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Resource does not exist <em>or the caller may not know it exists</em>. Authorization failures on
 * identifiers (IDOR attempts) deliberately use this type so existence is never leaked.
 */
public class NotFoundException extends ApiException {
  public NotFoundException(String resourceName) {
    super(HttpStatus.NOT_FOUND, "NOT_FOUND", resourceName + " not found");
  }
}
