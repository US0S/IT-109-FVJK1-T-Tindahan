package com.campus.events.dto;

import com.campus.events.model.TicketStatus;
import java.time.Instant;
import java.util.UUID;

public record SalesOrderRow(
  UUID orderId,
  String attendeeName,
  String eventTitle,
  String tierName,
  int quantity,
  TicketStatus status,
  String paymentReference,
  int unitPriceInCentavos,
  long totalInCentavos,
  Instant paidAt
) {}
