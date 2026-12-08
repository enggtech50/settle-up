package com.techengg.settleup.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class ConflictException extends ApiException {

  public ConflictException(String code, String message) {
    super(HttpStatus.CONFLICT, code, message);
  }

  public ConflictException(String code, String message, Map<String, Object> properties) {
    super(HttpStatus.CONFLICT, code, message, properties);
  }

  /** Optimistic-concurrency failure: the client edited a stale version. */
  public static ConflictException staleVersion(String entity, long currentVersion) {
    return new ConflictException("VERSION_CONFLICT",
      entity + " was changed by someone else. Reload to see the latest version.",
      Map.of("currentVersion", currentVersion));
  }
}
