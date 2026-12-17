package com.campus.events.service;

import com.campus.events.dto.TicketOrderDtos.OrderRequest;
import com.campus.events.dto.EventDtos.EventSummary;
import com.campus.events.dto.EventDtos.TicketTierResponse;
import com.campus.events.dto.EventDtos.UserSummary;
import com.campus.events.dto.TicketOrderResponse;
import com.campus.events.dto.TicketVerificationResponse;
import com.campus.events.model.EventStatus;
import com.campus.events.model.PaymentSession;
import com.campus.events.model.PaymentSessionStatus;
import com.campus.events.model.Role;
import com.campus.events.model.TicketOrder;
import com.campus.events.model.TicketStatus;
import com.campus.events.model.TicketTier;
import com.campus.events.model.User;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.repository.TicketTierRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;

@Service
public class TicketOrderService {
  private final TicketOrderRepository orders;
  private final TicketTierRepository tiers;
  private final TicketEmailService ticketEmails;

  @Autowired
  public TicketOrderService(
    TicketOrderRepository orders,
    TicketTierRepository tiers,
    TicketEmailService ticketEmails
  ) {
    this.orders = orders;
    this.tiers = tiers;
    this.ticketEmails = ticketEmails;
  }

  public TicketOrderService(TicketOrderRepository orders, TicketTierRepository tiers) {
    this(orders, tiers, null);
  }

  @Transactional(readOnly = true)
  public List<TicketOrderResponse> findAll(User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    List<TicketOrder> results = switch (actor.getRole()) {
      case SUPER_ADMIN -> orders.findAll();
      case EVENT_ORGANIZER -> orders.findByTier_Event_Organizer_Id(actor.getId());
      case ATTENDEE -> orders.findByAttendee_Id(actor.getId());
    };
    return results.stream().map(order -> toResponse(order, actor)).toList();
  }

  @Transactional
  @CacheEvict(cacheNames = {"published_events", "published_event_detail", "tier_remaining_counts"}, allEntries = true)
  public TicketOrderResponse create(OrderRequest request, User attendee) {
    if (attendee == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    if (attendee.getRole() != Role.ATTENDEE) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only attendees can purchase tickets");
    }
    TicketTier tier = tiers.findByIdForUpdate(request.tierId())
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tier not found"));
    if (tier.getEvent().getStatus() != EventStatus.PUBLISHED) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tickets are not available for this event");
    }
    if (request.quantity() < 1) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantity must be at least one");
    }
    if ((long) tier.getSoldCount() + request.quantity() > tier.getCapacity()) {
      int remaining = Math.max(0, tier.getCapacity() - tier.getSoldCount());
      throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        remaining == 0
          ? "This ticket tier just sold out. Refresh the event and choose another tier."
          : "Only " + remaining + " ticket" + (remaining == 1 ? "" : "s")
            + " remain in this tier. Refresh the event and adjust your quantity."
      );
    }

    TicketOrder order = new TicketOrder();
    order.setAttendee(attendee);
    order.setTier(tier);
    order.setQuantity(request.quantity());
    order.setUnitPriceInCentavos(tier.getPriceInCentavos());
    if (tier.getPriceInCentavos() == 0) {
      order.setStatus(TicketStatus.PAID);
      order.setPaymentReference("FREE");
      order.setPaidAt(Instant.now());
    } else {
      order.setStatus(TicketStatus.UNPAID);
    }
    tier.setSoldCount(tier.getSoldCount() + request.quantity());
    tiers.save(tier);
    TicketOrder saved = orders.save(order);
    if (saved.getStatus() == TicketStatus.PAID && ticketEmails != null) {
      ticketEmails.sendPaidTicketAsync(saved);
    }
    return toResponse(saved, attendee);
  }

  @Transactional
  public TicketOrderResponse verify(UUID ticketUuid, User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    TicketOrder order = orders.findByTicketUuidForUpdate(ticketUuid)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
    if (actor.getRole() == Role.EVENT_ORGANIZER
      && !order.getTier().getEvent().getOrganizer().getId().equals(actor.getId())) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot verify tickets for this event");
    }
    if (order.getStatus() == TicketStatus.USED) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ticket has already been used");
    }
    if (order.getStatus() != TicketStatus.PAID) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ticket is not paid");
    }
    order.setStatus(TicketStatus.USED);
    order.setUsedAt(Instant.now());
    order.setVerifiedBy(actor);
    return toResponse(orders.save(order), actor);
  }

  @Transactional
  public TicketVerificationResponse verifyForScanner(UUID ticketUuid, UUID eventId, User actor) {
    TicketOrderResponse result = verify(ticketUuid, actor);
    TicketOrder order = orders.findByTicketUuid(ticketUuid)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
    if (eventId != null && !order.getTier().getEvent().getId().equals(eventId)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ticket does not belong to the selected event");
    }
    return new TicketVerificationResponse(
      order.getTicketUuid(),
      order.getAttendee().getFullName() == null || order.getAttendee().getFullName().isBlank()
        ? order.getAttendee().getUsername()
        : order.getAttendee().getFullName(),
      order.getTier().getEvent().getTitle(),
      order.getTier().getName(),
      TicketStatus.USED,
      order.getUsedAt(),
      actor.getUsername()
    );
  }

  private TicketOrderResponse toResponse(TicketOrder order, User actor) {
    TicketTier tier = order.getTier();
    TicketOrderResponse.PendingCheckout pendingCheckout = null;
    if (actor.getRole() == Role.ATTENDEE
      && order.getAttendee().getId().equals(actor.getId())
      && order.getStatus() == TicketStatus.UNPAID) {
      PaymentSession pendingSession = order.getPaymentSession();
      if (pendingSession != null
        && pendingSession.getStatus() == PaymentSessionStatus.PENDING
        && pendingSession.getExternalSessionId() != null
        && pendingSession.getCheckoutUrl() != null) {
        pendingCheckout = new TicketOrderResponse.PendingCheckout(
          pendingSession.getReferenceId(),
          pendingSession.getCheckoutUrl()
        );
      }
    }
    return new TicketOrderResponse(
      order.getId(),
      new UserSummary(
        order.getAttendee().getId(),
        order.getAttendee().getUsername(),
        order.getAttendee().getRole()
      ),
      new TicketTierResponse(
        tier.getId(),
        new EventSummary(
          tier.getEvent().getId(),
          tier.getEvent().getTitle(),
          tier.getEvent().getStatus()
        ),
        tier.getName(),
        order.getUnitPriceInCentavos(),
        tier.getCapacity(),
        tier.getSoldCount()
      ),
      order.getTicketUuid(),
      order.getQuantity(),
      order.getStatus(),
      order.getPaymentReference(),
      order.getPaidAt(),
      order.getUsedAt(),
      order.getCreatedAt(),
      pendingCheckout
    );
  }
}
