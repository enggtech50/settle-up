package com.techengg.settleup.common.exception;

import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

public class ValidationException extends ApiException {

  public record FieldError(String field, String message) {
  }

  private final transient List<FieldError> errors;

  public ValidationException(String field, String message) {
    this(List.of(new FieldError(field, message)));
  }

  public ValidationException(List<FieldError> errors) {
    super(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
      errors.isEmpty() ? "Validation failed" : errors.getFirst().message(), Map.of());
    this.errors = List.copyOf(errors);
  }

  public List<FieldError> errors() {
    return errors;
  }
}
