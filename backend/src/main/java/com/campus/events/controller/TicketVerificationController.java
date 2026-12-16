package com.campus.events.controller;

import com.campus.events.dto.TicketVerificationResponse;
import com.campus.events.model.User;
import com.campus.events.service.TicketOrderService;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
public class TicketVerificationController {
  private final TicketOrderService orders;

  public TicketVerificationController(TicketOrderService orders) {
    this.orders = orders;
  }

  @PostMapping("/verify")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public TicketVerificationResponse verify(
    @Valid @RequestBody VerifyRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return orders.verifyForScanner(request.ticketUuid(), request.eventId(), actor);
  }

  public record VerifyRequest(
    @NotNull @JsonProperty("ticket_uuid") UUID ticketUuid,
    @JsonProperty("event_id") UUID eventId
  ) {}
}
