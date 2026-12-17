package com.campus.events.controller;

import com.campus.events.dto.TicketOrderDtos.OrderRequest;
import com.campus.events.dto.TicketOrderDtos.VerifyRequest;
import com.campus.events.dto.TicketOrderResponse;
import com.campus.events.model.User;
import com.campus.events.service.TicketOrderService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.service.TicketEmailService;
import com.campus.events.model.TicketStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ticket-orders")
public class TicketOrderController {
  private final TicketOrderService orders;
  private final TicketOrderRepository orderRepository;
  private final TicketEmailService ticketEmails;

  public TicketOrderController(
    TicketOrderService orders,
    TicketOrderRepository orderRepository,
    TicketEmailService ticketEmails
  ) {
    this.orders = orders;
    this.orderRepository = orderRepository;
    this.ticketEmails = ticketEmails;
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

  @PostMapping("/{orderId}/resend-ticket-email")
  @PreAuthorize("hasRole('ATTENDEE')")
  public java.util.Map<String, Boolean> resendTicketEmail(
    @PathVariable UUID orderId,
    @AuthenticationPrincipal User actor
  ) {
    var order = orderRepository.findById(orderId)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket order not found"));
    if (!order.getAttendee().getId().equals(actor.getId())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot resend another attendee's ticket");
    }
    if (order.getStatus() != TicketStatus.PAID && order.getStatus() != TicketStatus.USED) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only paid tickets can be emailed");
    }
    ticketEmails.resend(order);
    return java.util.Map.of("sent", true);
  }
}
