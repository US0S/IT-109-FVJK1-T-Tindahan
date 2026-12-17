package com.campus.events.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CaptchaServiceTest {
  @Test
  void verifiesTokenWithGoogleSiteverifyAndAcceptsSuccessResponse() throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/siteverify", exchange -> {
      String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      if (!request.contains("secret=test-secret") || !request.contains("response=test-token")) {
        exchange.sendResponseHeaders(400, -1);
        exchange.close();
        return;
      }
      byte[] body = "{\"success\":true}".getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
    });
    server.start();
    try {
      CaptchaService service = new CaptchaService(
        true,
        "recaptcha_v2",
        "test-secret",
        "http://127.0.0.1:" + server.getAddress().getPort() + "/siteverify",
        new ObjectMapper()
      );
      service.verify("test-token");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void rejectsMissingTokenWithoutCallingGoogle() {
    CaptchaService service = new CaptchaService(
      true,
      "google-recaptcha-v2",
      "test-secret",
      "https://www.google.com/recaptcha/api/siteverify",
      new ObjectMapper()
    );

    ResponseStatusException exception = assertThrows(
      ResponseStatusException.class,
      () -> service.verify(" ")
    );

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
  }

  @Test
  void reportsMissingSecretAsServerConfigurationError() {
    CaptchaService service = new CaptchaService(
      true,
      "google-recaptcha-v2",
      "",
      "https://www.google.com/recaptcha/api/siteverify",
      new ObjectMapper()
    );

    ResponseStatusException exception = assertThrows(
      ResponseStatusException.class,
      () -> service.verify("test-token")
    );

    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatusCode());
  }

  @Test
  void rejectsFailedGoogleVerification() throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/siteverify", exchange -> {
      byte[] body = "{\"success\":false}".getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
    });
    server.start();
    try {
      CaptchaService service = new CaptchaService(
        true,
        "google-recaptcha-v2",
        "test-secret",
        "http://127.0.0.1:" + server.getAddress().getPort() + "/siteverify",
        new ObjectMapper()
      );
      ResponseStatusException exception = assertThrows(
        ResponseStatusException.class,
        () -> service.verify("invalid-token")
      );
      assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    } finally {
      server.stop(0);
    }
  }
}
