package com.campus.events.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import com.campus.events.model.TicketStatus;
import java.util.UUID;

public final class TicketOrderDtos {
  private TicketOrderDtos() {}

  public record OrderRequest(
    @NotNull UUID tierId,
    @Positive int quantity,
    TicketStatus status,
    String paymentReference
  ) {}

  public record VerifyRequest(@NotNull UUID ticketUuid) {}
}
