package com.techengg.settleup.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

/** Base class for errors that map to a well-defined HTTP response. */
public class ApiException extends RuntimeException {

  private final HttpStatus status;
  private final String code;
  private final transient Map<String, Object> properties;

  public ApiException(HttpStatus status, String code, String message) {
    this(status, code, message, Map.of());
  }

  public ApiException(HttpStatus status, String code, String message, Map<String, Object> properties) {
    super(message);
    this.status = status;
    this.code = code;
    this.properties = properties == null ? Map.of() : properties;
  }

  public HttpStatus status() {
    return status;
  }

  public String code() {
    return code;
  }

  public Map<String, Object> properties() {
    return properties;
  }
}
