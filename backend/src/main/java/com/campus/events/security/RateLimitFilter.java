package com.campus.events.security;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Cache;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RateLimitFilter extends OncePerRequestFilter {
  private final boolean enabled;
  private final int authLimit;
  private final int checkoutLimit;
  private final int verifyLimit;
  private final int recoveryLimit;
  private final Cache<String, Window> windows = Caffeine.newBuilder()
    .expireAfterWrite(Duration.ofMinutes(2))
    .maximumSize(100_000)
    .build();

  public RateLimitFilter(
    @Value("${app.security.rate-limit.enabled:true}") boolean enabled,
    @Value("${app.security.rate-limit.auth-per-minute:10}") int authLimit,
    @Value("${app.security.rate-limit.checkout-per-minute:10}") int checkoutLimit,
    @Value("${app.security.rate-limit.verify-per-minute:60}") int verifyLimit,
    @Value("${app.security.rate-limit.recovery-per-minute:5}") int recoveryLimit
  ) {
    this.enabled = enabled;
    this.authLimit = authLimit;
    this.checkoutLimit = checkoutLimit;
    this.verifyLimit = verifyLimit;
    this.recoveryLimit = recoveryLimit;
  }

  @Override
  protected void doFilterInternal(
    HttpServletRequest request,
    HttpServletResponse response,
    FilterChain chain
  ) throws ServletException, IOException {
    if (!enabled) {
      chain.doFilter(request, response);
      return;
    }
    String path = request.getRequestURI();
    Integer limit = null;
    if (path.startsWith("/api/auth/")) limit = authLimit;
    if (path.startsWith("/api/auth/forgot-password")
      || path.startsWith("/api/auth/reset-password")) limit = recoveryLimit;
    if (path.startsWith("/api/payments/checkout")) limit = checkoutLimit;
    if (path.startsWith("/api/ticket-orders/verify") || path.startsWith("/api/tickets/verify")) limit = verifyLimit;
    if (limit == null) {
      chain.doFilter(request, response);
      return;
    }

    String client = request.getRemoteAddr();
    String key = path + ":" + client;
    Window window = windows.get(key, ignored -> new Window(Duration.ofMinutes(1)));
    if (window.expired()) {
      windows.invalidate(key);
      window = new Window(Duration.ofMinutes(1));
      windows.put(key, window);
    }
    if (window.count.incrementAndGet() > limit) {
      response.setStatus(429);
      response.setHeader("Retry-After", "60");
      response.setContentType("application/json");
      response.getWriter().write("""
        {"timestamp":"%s","status":429,"error":"Too Many Requests","message":"Rate limit exceeded. Please wait before retrying.","path":"%s","fieldErrors":{}}
        """.formatted(java.time.Instant.now(), path));
      return;
    }
    chain.doFilter(request, response);
  }

  private static class Window {
    private final AtomicInteger count = new AtomicInteger();
    private final long expiresAtMillis;
    private Window(Duration duration) {
      this.expiresAtMillis = System.currentTimeMillis() + duration.toMillis();
    }
    boolean expired() { return System.currentTimeMillis() >= expiresAtMillis; }
  }
}
