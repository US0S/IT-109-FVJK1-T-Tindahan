package com.campus.events.dto;

import com.campus.events.model.TicketStatus;
import java.time.Instant;
import java.util.UUID;

public record ReceiptResponse(
  UUID orderReference,
  String paymentReference,
  Attendee attendee,
  Event event,
  Tier tier,
  long totalInCentavos,
  String currency,
  String paymentMethod,
  TicketStatus status,
  Instant timestamp,
  Instant paidAt
) {
  public record Attendee(String name, String email) {}
  public record Event(String name, String venue) {}
  public record Tier(String name, int quantity, int unitPriceInCentavos) {}
}
