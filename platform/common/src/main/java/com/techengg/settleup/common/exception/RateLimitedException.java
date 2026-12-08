package com.techengg.settleup.common.exception;

import org.springframework.http.HttpStatus;

import java.util.Map;

public class RateLimitedException extends ApiException {

  public RateLimitedException(long retryAfterSeconds) {
    super(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests. Try again shortly.",
      Map.of("retryAfterSeconds", retryAfterSeconds));
  }
}
