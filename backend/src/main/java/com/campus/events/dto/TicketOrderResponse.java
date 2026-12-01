package com.campus.events.dto;

import com.campus.events.dto.EventDtos.TicketTierResponse;
import com.campus.events.dto.EventDtos.UserSummary;
import com.campus.events.model.TicketStatus;
import java.time.Instant;
import java.util.UUID;

public record TicketOrderResponse(
  UUID id,
  UserSummary attendee,
  TicketTierResponse tier,
  UUID ticketUuid,
  int quantity,
  TicketStatus status,
  String paymentReference,
  Instant paidAt,
  Instant usedAt,
  Instant createdAt,
  PendingCheckout pendingCheckout
) {
  public record PendingCheckout(String referenceId, String checkoutUrl) {}
}
