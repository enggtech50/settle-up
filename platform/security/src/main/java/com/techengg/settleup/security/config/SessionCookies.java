package com.techengg.settleup.security.config;

import com.techengg.settleup.security.properties.SecurityProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/** Writes/reads the HttpOnly session cookie. The token itself is opaque; only its hash is stored server-side. */
@Component
public class SessionCookies {

  private final SecurityProperties props;

  public SessionCookies(SecurityProperties props) {
    this.props = props;
  }

  public void write(HttpServletResponse response, String rawToken, Duration maxAge) {
    response.addHeader(HttpHeaders.SET_COOKIE, base(rawToken).maxAge(maxAge).build().toString());
  }

  public void clear(HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, base("").maxAge(0).build().toString());
  }

  public Optional<String> read(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return Optional.empty();
    }
    for (Cookie c : cookies) {
      if (props.cookie().name().equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
        return Optional.of(c.getValue());
      }
    }
    return Optional.empty();
  }

  private ResponseCookie.ResponseCookieBuilder base(String value) {
    return ResponseCookie.from(props.cookie().name(), value)
      .httpOnly(true)
      .secure(props.cookie().secure())
      .sameSite(props.cookie().sameSite())
      .path("/");
  }
}
