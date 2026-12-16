package com.campus.events.dto;

import com.campus.events.model.TicketStatus;
import java.time.Instant;
import java.util.UUID;

public record TicketVerificationResponse(
  UUID ticketUuid,
  String attendeeName,
  String eventTitle,
  String tierName,
  TicketStatus status,
  Instant usedAt,
  String verifiedBy
) {}
