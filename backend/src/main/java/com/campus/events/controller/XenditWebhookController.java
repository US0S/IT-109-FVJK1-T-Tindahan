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
    boolean flatInvoiceCallback = eventType == null || eventType.isBlank();
    if (flatInvoiceCallback) {
      String status = stringValue(body.get("status"));
      eventType = switch (status == null ? "" : status.toUpperCase(java.util.Locale.ROOT)) {
        case "PAID", "SETTLED" -> "invoice.paid";
        case "EXPIRED", "VOIDED" -> "invoice.expired";
        default -> throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST,
          "Xendit invoice callback status is missing or unsupported"
        );
      };
      eventId = null;
    }
    boolean invoiceEvent = eventType.startsWith("invoice.");
    Object data = body.get("data");
    String externalCheckoutId = null;
    if (data instanceof Map<?, ?> dataMap) {
      externalCheckoutId = stringValue(
        invoiceEvent ? dataMap.get("id") : dataMap.get("payment_session_id")
      );
      if (invoiceEvent && externalCheckoutId == null) {
        externalCheckoutId = stringValue(dataMap.get("invoice_id"));
      }
    } else if (flatInvoiceCallback) {
      externalCheckoutId = stringValue(body.get("id"));
    } else if (!invoiceEvent) {
      externalCheckoutId = stringValue(body.get("payment_session_id"));
    }
    boolean processed = payments.processWebhook(
      callbackToken,
      eventType,
      eventId,
      externalCheckoutId
    );
    return Map.of("received", true, "processed", processed);
  }

  private String stringValue(Object value) {
    return value instanceof String text ? text : null;
  }
}
