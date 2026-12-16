package com.campus.events.controller;

import com.campus.events.service.PaymentService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/webhooks")
public class XenditWebhookController {
  private final PaymentService payments;

  public XenditWebhookController(PaymentService payments) {
    this.payments = payments;
  }

  @PostMapping("/xendit")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public Map<String, Boolean> receive(
    @RequestHeader(value = "x-callback-token", required = false) String callbackToken,
    @RequestBody Map<String, Object> body
  ) {
    String eventType = stringValue(body.get("event"));
    String eventId = stringValue(body.get("id"));
    Object data = body.get("data");
    String sessionId = data instanceof Map<?, ?> dataMap
      ? stringValue(dataMap.get("payment_session_id"))
      : stringValue(body.get("payment_session_id"));
    if (eventType == null || eventType.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook event is missing");
    }
    boolean processed = payments.processWebhook(callbackToken, eventType, eventId, sessionId);
    return Map.of("received", true, "processed", processed);
  }

  private String stringValue(Object value) {
    return value instanceof String text ? text : null;
  }
}
