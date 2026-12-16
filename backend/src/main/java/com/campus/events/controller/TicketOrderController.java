package com.campus.events.controller;

import com.campus.events.dto.TicketOrderDtos.OrderRequest;
import com.campus.events.dto.TicketOrderDtos.VerifyRequest;
import com.campus.events.dto.TicketOrderResponse;
import com.campus.events.model.User;
import com.campus.events.service.TicketOrderService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ticket-orders")
public class TicketOrderController {
  private final TicketOrderService orders;

  public TicketOrderController(TicketOrderService orders) {
    this.orders = orders;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('ATTENDEE','EVENT_ORGANIZER','SUPER_ADMIN')")
  public List<TicketOrderResponse> findAll(@AuthenticationPrincipal User actor) {
    return orders.findAll(actor);
  }

  @PostMapping
  @PreAuthorize("hasRole('ATTENDEE')")
  public TicketOrderResponse create(
    @Valid @RequestBody OrderRequest request,
    @AuthenticationPrincipal User attendee
  ) {
    return orders.create(request, attendee);
  }

  @PostMapping("/verify")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public TicketOrderResponse verify(
    @Valid @RequestBody VerifyRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return orders.verify(request.ticketUuid(), actor);
  }
}
