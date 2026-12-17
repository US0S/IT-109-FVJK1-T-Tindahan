package com.campus.events.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CaptchaService {
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);
  private final boolean enabled;
  private final String provider;
  private final String secretKey;
  private final String verifyUrl;
  private final ObjectMapper mapper;
  private final HttpClient httpClient;

  public CaptchaService(
    @Value("${app.captcha.enabled:false}") boolean enabled,
    @Value("${app.captcha.provider:google-recaptcha-v2}") String provider,
    @Value("${app.captcha.secret-key:}") String secretKey,
    @Value("${app.captcha.verify-url:https://www.google.com/recaptcha/api/siteverify}") String verifyUrl,
    ObjectMapper mapper
  ) {
    this.enabled = enabled;
    this.provider = provider;
    this.secretKey = secretKey;
    this.verifyUrl = verifyUrl;
    this.mapper = mapper;
    this.httpClient = HttpClient.newBuilder()
      .connectTimeout(CONNECT_TIMEOUT)
      .build();
  }

  public void verify(String token) {
    if (!enabled) return;
    if (!"google-recaptcha-v2".equalsIgnoreCase(provider)
      && !"recaptcha_v2".equalsIgnoreCase(provider)) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Configured CAPTCHA provider is unsupported");
    }
    if (token == null || token.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CAPTCHA verification is required");
    }
    if (secretKey.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "CAPTCHA verification is not configured");
    }
    String form = "secret=" + URLEncoder.encode(secretKey, StandardCharsets.UTF_8)
      + "&response=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    try {
      HttpResponse<String> response = httpClient.send(
        HttpRequest.newBuilder(URI.create(verifyUrl))
          .timeout(REQUEST_TIMEOUT)
          .header("Content-Type", "application/x-www-form-urlencoded")
          .POST(HttpRequest.BodyPublishers.ofString(form))
          .build(),
        HttpResponse.BodyHandlers.ofString()
      );
      JsonNode body = mapper.readTree(response.body());
      if (response.statusCode() < 200 || response.statusCode() >= 300
        || !body.path("success").asBoolean(false)) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CAPTCHA verification failed");
      }
    } catch (ResponseStatusException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "CAPTCHA verification is unavailable");
    }
  }
}
