package com.techengg.settleup.security.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "settleup.security")
public record SecurityProperties(
  List<String> allowedOrigins,
  Cookie cookie,
  Session session,
  RateLimit rateLimit) {

  public SecurityProperties {
    allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    cookie = cookie == null ? new Cookie(null, null, null) : cookie;
    session = session == null ? new Session(null, null) : session;
    rateLimit = rateLimit == null ? new RateLimit(null, null, null, null) : rateLimit;
  }

  /** Session cookie settings. In production use name "__Host-su_session" with secure=true. */
  public record Cookie(String name, Boolean secure, String sameSite) {
    public Cookie {
      name = name == null ? "su_session" : name;
      secure = secure == null ? Boolean.TRUE : secure;
      sameSite = sameSite == null ? "Lax" : sameSite;
    }
  }

  public record Session(Duration idleTimeout, Duration absoluteTimeout) {
    public Session {
      idleTimeout = idleTimeout == null ? Duration.ofDays(14) : idleTimeout;
      absoluteTimeout = absoluteTimeout == null ? Duration.ofDays(60) : absoluteTimeout;
    }
  }

  public record RateLimit(Boolean enabled, Integer authPerMinute, Integer invitationsPer10Minutes,
                          Integer apiPerMinute) {
    public RateLimit {
      enabled = enabled == null ? Boolean.TRUE : enabled;
      authPerMinute = authPerMinute == null ? 10 : authPerMinute;
      invitationsPer10Minutes = invitationsPer10Minutes == null ? 30 : invitationsPer10Minutes;
      apiPerMinute = apiPerMinute == null ? 600 : apiPerMinute;
    }
  }
}
