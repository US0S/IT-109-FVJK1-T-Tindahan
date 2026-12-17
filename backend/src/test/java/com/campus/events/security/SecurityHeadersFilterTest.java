package com.campus.events.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SecurityHeadersFilterTest {
  @Test
  void allowsRecaptchaAndConfiguredObjectStorageWithoutInlineScripts() throws Exception {
    SecurityHeadersFilter filter = new SecurityHeadersFilter(
      "https://storage.example.test/public",
      "http://127.0.0.1:9000"
    );
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/events");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, (servletRequest, servletResponse) -> {});

    String policy = response.getHeader("Content-Security-Policy");
    assertTrue(policy.contains("script-src 'self' https://www.google.com https://www.gstatic.com"));
    assertTrue(policy.contains("frame-src 'self' https://www.google.com https://recaptcha.google.com"));
    assertTrue(policy.contains("connect-src 'self'"));
    assertTrue(policy.contains("img-src 'self' data: https://www.gstatic.com https://storage.example.test"));
    assertFalse(policy.substring(policy.indexOf("script-src"), policy.indexOf("; style-src"))
      .contains("'unsafe-inline'"));
    assertEquals("nosniff", response.getHeader("X-Content-Type-Options"));
    assertEquals("strict-origin-when-cross-origin", response.getHeader("Referrer-Policy"));
  }
}
