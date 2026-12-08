package com.techengg.settleup.security.config;

import com.techengg.settleup.security.filter.SessionCookieAuthenticationFilter;
import com.techengg.settleup.security.properties.SecurityProperties;
import com.techengg.settleup.security.utility.SpaCsrfTokenRequestHandler;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties(SecurityProperties.class)
class SecurityConfiguration {

  static final String[] PUBLIC_POST = {
    "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/google",
    "/api/v1/auth/password/forgot", "/api/v1/auth/password/reset"
  };

  @Bean
  SecurityFilterChain apiSecurity(HttpSecurity http, SessionCookies cookies, SessionAuthenticator authenticator,
    SecurityProperties props, @Value("${management.server.port:-1}") int managementPort,
    @Value("${server.port:8080}") int serverPort) throws Exception {

    CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
    csrfRepository.setCookieCustomizer(c -> c.secure(props.cookie().secure()).sameSite("Lax").path("/"));

    http
      .csrf(csrf -> csrf
        .csrfTokenRepository(csrfRepository)
        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
      .cors(cors -> cors.configurationSource(corsSource(props)))
      .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .httpBasic(b -> b.disable())
      .formLogin(f -> f.disable())
      .logout(l -> l.disable())
      .requestCache(rc -> rc.disable())
      .addFilterBefore(new SessionCookieAuthenticationFilter(cookies, authenticator),
        AnonymousAuthenticationFilter.class)
      .authorizeHttpRequests(auth -> auth
        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
        .requestMatchers(HttpMethod.POST, PUBLIC_POST).permitAll()
        .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf", "/api/v1/auth/providers",
          "/api/v1/invitations/preview/*").permitAll()
        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").permitAll()
        // Metrics are only reachable on the separate, non-public management port.
        .requestMatchers(req -> managementPort > 0 && managementPort != serverPort
          && req.getLocalPort() == managementPort).permitAll()
        .requestMatchers("/actuator/**").denyAll()
        .anyRequest().authenticated())
      .exceptionHandling(e -> e
        .authenticationEntryPoint((req, res, ex) -> writeProblem(res, HttpStatus.UNAUTHORIZED,
          "UNAUTHENTICATED", "Sign in to continue."))
        .accessDeniedHandler((req, res, ex) -> {
          boolean csrf = ex instanceof org.springframework.security.web.csrf.CsrfException;
          writeProblem(res, HttpStatus.FORBIDDEN, csrf ? "CSRF_INVALID" : "FORBIDDEN",
            csrf ? "Your session security token is missing or expired. Refresh and try again."
              : "You do not have permission to perform this action.");
        }))
      .headers(h -> h
        .contentSecurityPolicy(csp -> csp.policyDirectives(
          "default-src 'none'; frame-ancestors 'none'; base-uri 'none'"))
        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
        .frameOptions(f -> f.deny())
        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(
          Duration.ofDays(365).toSeconds())));
    return http.build();
  }

  private static void writeProblem(jakarta.servlet.http.HttpServletResponse res, HttpStatus status, String code,
                                   String message) throws java.io.IOException {
    res.setStatus(status.value());
    res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    String requestId = org.slf4j.MDC.get("requestId");
    res.getWriter().write("{\"type\":\"https://settleup.app/problems/" + code.toLowerCase().replace('_', '-')
      + "\",\"title\":\"" + status.getReasonPhrase() + "\",\"status\":" + status.value()
      + ",\"detail\":\"" + message + "\",\"code\":\"" + code + "\""
      + (requestId != null ? ",\"requestId\":\"" + requestId + "\"" : "") + "}");
  }

  private static CorsConfigurationSource corsSource(SecurityProperties props) {
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    if (props.allowedOrigins().isEmpty()) {
      return source; // same-origin deployment: no cross-origin access at all
    }
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(props.allowedOrigins());
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN", "Idempotency-Key", "If-Match",
      "X-Request-Id"));
    config.setExposedHeaders(List.of("X-Request-Id", "Idempotency-Replayed", "Retry-After",
      "Content-Disposition"));
    config.setAllowCredentials(true);
    config.setMaxAge(Duration.ofHours(1));
    source.registerCorsConfiguration("/api/**", config);
    return source;
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);
    DelegatingPasswordEncoder encoder = new DelegatingPasswordEncoder("bcrypt",
      java.util.Map.of("bcrypt", bcrypt));
    encoder.setDefaultPasswordEncoderForMatches(bcrypt);
    return encoder;
  }
}
