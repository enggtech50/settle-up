package com.techengg.settleup.security.filter;

import com.techengg.settleup.security.properties.SecurityProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

  @Test
  void blocksAfterLimitWithinWindow() {
    Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:10Z"), ZoneOffset.UTC);
    RateLimitFilter filter = new RateLimitFilter(new SecurityProperties(List.of(), null, null, null), clock);
    for (int i = 0; i < 10; i++) {
      assertThat(filter.check("auth:1.2.3.4", 10, 60_000)).isZero();
    }
    assertThat(filter.check("auth:1.2.3.4", 10, 60_000)).isEqualTo(50);
    assertThat(filter.check("auth:5.6.7.8", 10, 60_000)).isZero();
  }

  @Test
  void fingerprintDependsOnBodyAndPath() {
    String a = IdempotencyFilter.fingerprint("POST", "/api/v1/transactions", null, "{\"a\":1}".getBytes());
    String b = IdempotencyFilter.fingerprint("POST", "/api/v1/transactions", null, "{\"a\":2}".getBytes());
    String c = IdempotencyFilter.fingerprint("POST", "/api/v1/groups", null, "{\"a\":1}".getBytes());
    assertThat(a).isNotEqualTo(b).isNotEqualTo(c);
    assertThat(a).isEqualTo(IdempotencyFilter.fingerprint("POST", "/api/v1/transactions", null, "{\"a\":1}".getBytes()));
  }
}
