package com.techengg.settleup.security.filter;

import com.techengg.settleup.security.properties.SecurityProperties;
import com.techengg.settleup.security.utility.ClientInfo;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * In-memory fixed-window rate limiting keyed by client IP and rule. Sized for a single API instance; for a
 * horizontally scaled deployment move the counters to a shared store (documented in docs/security.md).
 */
public class RateLimitFilter extends OncePerRequestFilter {

  private static final Pattern AUTH = Pattern.compile(
    "^/api/v1/auth/(login|register|google|password/forgot|password/reset|link/google)$");
  private static final Pattern INVITES = Pattern.compile(
    "^/api/v1/(groups/[^/]+/invitations|invitations/(accept|reject))$");

  private record Window(long windowStart, AtomicInteger count) {
  }

  private final Map<String, Window> windows = new ConcurrentHashMap<>();
  private final SecurityProperties.RateLimit config;
  private final Clock clock;

  public RateLimitFilter(SecurityProperties props, Clock clock) {
    this.config = props.rateLimit();
    this.clock = clock;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !config.enabled() || !request.getRequestURI().startsWith("/api/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
    throws ServletException, IOException {
    String path = request.getRequestURI();
    String ip = ClientInfo.ip(request);
    boolean mutating = !"GET".equals(request.getMethod()) && !"HEAD".equals(request.getMethod());
    long retry;
    if (mutating && AUTH.matcher(path).matches()) {
      retry = check("auth:" + ip, config.authPerMinute(), 60_000);
    } else if (mutating && INVITES.matcher(path).matches()) {
      retry = check("invite:" + ip, config.invitationsPer10Minutes(), 600_000);
    } else {
      retry = check("api:" + ip, config.apiPerMinute(), 60_000);
    }
    if (retry > 0) {
      response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
      response.setHeader("Retry-After", String.valueOf(retry));
      response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
      response.getWriter().write("{\"title\":\"Too Many Requests\",\"status\":429,\"code\":\"RATE_LIMITED\","
        + "\"detail\":\"Too many requests. Try again in " + retry + " seconds.\",\"retryAfterSeconds\":"
        + retry + "}");
      return;
    }
    chain.doFilter(request, response);
  }

  /** @return 0 when allowed, otherwise seconds until the window resets. */
  long check(String key, int limit, long windowMillis) {
    long now = clock.millis();
    long windowStart = now - (now % windowMillis);
    Window w = windows.compute(key, (k, existing) ->
      existing == null || existing.windowStart() != windowStart
        ? new Window(windowStart, new AtomicInteger()) : existing);
    int count = w.count().incrementAndGet();
    if (count <= limit) {
      return 0;
    }
    return Math.max(1, (windowStart + windowMillis - now + 999) / 1000);
  }

  @Scheduled(fixedDelay = 300_000)
  void evictExpired() {
    long cutoff = clock.millis() - 600_000;
    windows.entrySet().removeIf(e -> e.getValue().windowStart() < cutoff);
  }
}
