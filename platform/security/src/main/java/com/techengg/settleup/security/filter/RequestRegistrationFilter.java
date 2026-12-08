package com.techengg.settleup.security.filter;

import com.techengg.settleup.security.properties.SecurityProperties;
import com.techengg.settleup.security.store.IdempotencyStore;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Servlet-filter ordering: rate limiting runs before Spring Security (order -100) so brute-force attempts are cut
 * off early; idempotency runs after it because it needs the authenticated user.
 */
@Configuration(proxyBeanMethods = false)
class RequestRegistrationFilter {

  @Bean
  FilterRegistrationBean<RateLimitFilter> rateLimitFilter(SecurityProperties props, Clock clock) {
    FilterRegistrationBean<RateLimitFilter> bean = new FilterRegistrationBean<>(new RateLimitFilter(props, clock));
    bean.setOrder(-200);
    bean.addUrlPatterns("/api/*");
    return bean;
  }

  @Bean
  RateLimitFilter rateLimitFilterBean(FilterRegistrationBean<RateLimitFilter> registration) {
    return registration.getFilter();
  }

  @Bean
  FilterRegistrationBean<IdempotencyFilter> idempotencyFilter(IdempotencyStore store) {
    FilterRegistrationBean<IdempotencyFilter> bean = new FilterRegistrationBean<>(new IdempotencyFilter(store));
    bean.setOrder(0);
    bean.addUrlPatterns("/api/*");
    return bean;
  }
}
