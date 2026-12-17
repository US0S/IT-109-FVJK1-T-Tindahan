package com.campus.events.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityHeadersFilter extends OncePerRequestFilter {
  private final String contentSecurityPolicy;

  public SecurityHeadersFilter(
    @Value("${object-storage.public-base-url:}") String objectStoragePublicBaseUrl,
    @Value("${object-storage.endpoint:}") String objectStorageEndpoint
  ) {
    String imageSources = "'self' data: https://www.gstatic.com";
    String storageUrl = objectStoragePublicBaseUrl.isBlank()
      ? objectStorageEndpoint
      : objectStoragePublicBaseUrl;
    if (!storageUrl.isBlank()) {
      URI storageUri = URI.create(storageUrl);
      if (storageUri.getHost() == null
        || !("http".equalsIgnoreCase(storageUri.getScheme())
          || "https".equalsIgnoreCase(storageUri.getScheme()))) {
        throw new IllegalArgumentException("Object storage public URL must be an HTTP(S) URL");
      }
      imageSources += " " + storageUri.getScheme() + "://" + storageUri.getHost()
        + (storageUri.getPort() < 0 ? "" : ":" + storageUri.getPort());
    }

    contentSecurityPolicy = "default-src 'self'; base-uri 'self'; object-src 'none'; "
      + "frame-ancestors 'none'; form-action 'self'; "
      + "script-src 'self' https://www.google.com https://www.gstatic.com https://accounts.google.com; "
      + "style-src 'self' 'unsafe-inline' https://accounts.google.com; "
      + "img-src " + imageSources + "; "
      + "font-src 'self' data: https://fonts.gstatic.com; "
      + "media-src 'self'; "
      + "frame-src 'self' https://www.google.com https://recaptcha.google.com https://accounts.google.com; "
      + "connect-src 'self' http://127.0.0.1:3002 http://localhost:3002 "
      + "https://www.google.com https://www.gstatic.com https://accounts.google.com https://api.xendit.co";
  }

  @Override
  protected void doFilterInternal(
    HttpServletRequest request,
    HttpServletResponse response,
    FilterChain chain
  ) throws ServletException, IOException {
    response.setHeader("Content-Security-Policy", contentSecurityPolicy);
    response.setHeader("X-Content-Type-Options", "nosniff");
    response.setHeader("X-Frame-Options", "DENY");
    response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
    response.setHeader("Permissions-Policy",
      "camera=(self \"http://127.0.0.1:3000\" \"http://localhost:3000\"), geolocation=(), microphone=()");
    chain.doFilter(request, response);
  }
}
