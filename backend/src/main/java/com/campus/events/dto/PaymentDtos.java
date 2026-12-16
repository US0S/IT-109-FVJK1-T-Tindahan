package com.campus.events.dto;

import com.campus.events.model.PaymentSessionStatus;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PaymentDtos {
  private PaymentDtos() {}

  public record CheckoutRequest(
    @NotEmpty @Size(max = 25) List<@NotNull UUID> orderIds,
    @Size(max = 120) String contactName
  ) {}

  public record PaymentResponse(
    String referenceId,
    PaymentSessionStatus status,
    long amountInCentavos,
    String checkoutUrl,
    Instant expiresAt
  ) {}
}
