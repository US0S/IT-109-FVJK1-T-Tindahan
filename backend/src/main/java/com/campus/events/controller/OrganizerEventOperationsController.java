package com.campus.events.controller;

import com.campus.events.dto.TicketVerificationResponse;
import com.campus.events.model.CampusEvent;
import com.campus.events.model.Role;
import com.campus.events.model.TicketStatus;
import com.campus.events.model.User;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.TicketOrderRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/organizer/events")
public class OrganizerEventOperationsController {
  private final CampusEventRepository events;
  private final TicketOrderRepository orders;

  public OrganizerEventOperationsController(
    CampusEventRepository events,
    TicketOrderRepository orders
  ) {
    this.events = events;
    this.orders = orders;
  }

  @GetMapping("/{eventId}/check-ins")
  @PreAuthorize("hasAnyRole('EVENT_ORGANIZER','SUPER_ADMIN')")
  public List<TicketVerificationResponse> recentCheckIns(
    @PathVariable UUID eventId,
    @AuthenticationPrincipal User actor
  ) {
    CampusEvent event = events.findById(eventId)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Event not found"));
    if (actor.getRole() == Role.EVENT_ORGANIZER
      && !event.getOrganizer().getId().equals(actor.getId())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot view check-ins for this event");
    }

    return orders.findByTier_Event_IdAndStatusOrderByUsedAtDesc(
        eventId,
        TicketStatus.USED,
        PageRequest.of(0, 50)
      ).stream()
      .map(order -> new TicketVerificationResponse(
        order.getTicketUuid(),
        order.getAttendee().getFullName() == null || order.getAttendee().getFullName().isBlank()
          ? order.getAttendee().getUsername()
          : order.getAttendee().getFullName(),
        event.getTitle(),
        order.getTier().getName(),
        order.getStatus(),
        order.getUsedAt(),
        order.getVerifiedBy() == null ? null : order.getVerifiedBy().getUsername()
      ))
      .toList();
  }
}
