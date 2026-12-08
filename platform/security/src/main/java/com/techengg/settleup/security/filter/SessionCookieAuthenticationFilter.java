package com.techengg.settleup.security.filter;

import com.techengg.settleup.security.config.SessionAuthenticator;
import com.techengg.settleup.security.config.SessionCookies;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/** Authenticates requests that carry a valid session cookie. Invalid/expired cookies simply leave the request anonymous. */
public class SessionCookieAuthenticationFilter extends OncePerRequestFilter {

  private final SessionCookies cookies;
  private final SessionAuthenticator authenticator;

  public SessionCookieAuthenticationFilter(SessionCookies cookies, SessionAuthenticator authenticator) {
    this.cookies = cookies;
    this.authenticator = authenticator;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
    throws ServletException, IOException {
    cookies.read(request).flatMap(authenticator::authenticate).ifPresent(user -> {
      var auth = new UsernamePasswordAuthenticationToken(user, null,
        List.of(new SimpleGrantedAuthority("ROLE_USER")));
      SecurityContext ctx = SecurityContextHolder.createEmptyContext();
      ctx.setAuthentication(auth);
      SecurityContextHolder.setContext(ctx);
      MDC.put("userId", user.userId());
    });
    try {
      chain.doFilter(request, response);
    } finally {
      MDC.remove("userId");
    }
  }
}
