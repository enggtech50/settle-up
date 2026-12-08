package com.techengg.settleup.common.utility.web;

import com.techengg.settleup.common.exception.ValidationException;

/** Validated pagination input. Page numbers are zero-based; size is capped to protect the server. */
public record PageRequestParams(int page, int size) {

  public static final int MAX_SIZE = 100;

  public static PageRequestParams of(Integer page, Integer size) {
    int p = page == null ? 0 : page;
    int s = size == null ? 20 : size;
    if (p < 0) {
      throw new ValidationException("page", "page must be >= 0");
    }
    if (s < 1 || s > MAX_SIZE) {
      throw new ValidationException("size", "size must be between 1 and " + MAX_SIZE);
    }
    return new PageRequestParams(p, s);
  }

  public long offset() {
    return (long) page * size;
  }
}
