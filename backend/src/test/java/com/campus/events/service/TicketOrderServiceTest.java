package com.campus.events.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.campus.events.dto.TicketOrderDtos.OrderRequest;
import com.campus.events.dto.TicketOrderResponse;
import com.campus.events.model.CampusEvent;
import com.campus.events.model.EventStatus;
import com.campus.events.model.Role;
import com.campus.events.model.TicketOrder;
import com.campus.events.model.TicketStatus;
import com.campus.events.model.TicketTier;
import com.campus.events.model.User;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.repository.TicketTierRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class TicketOrderServiceTest {
  @Mock
  private TicketOrderRepository orders;

  @Mock
  private TicketTierRepository tiers;

  @InjectMocks
  private TicketOrderService service;

  private User attendee;
  private TicketTier tier;

  @BeforeEach
  void setUp() {
    attendee = new User();
    attendee.setId(UUID.randomUUID());
    attendee.setRole(Role.ATTENDEE);

    CampusEvent event = new CampusEvent();
    event.setStatus(EventStatus.PUBLISHED);

    tier = new TicketTier();
    tier.setId(UUID.randomUUID());
    tier.setEvent(event);
    tier.setCapacity(3);
    tier.setSoldCount(1);
    tier.setPriceInCentavos(15000);
  }

  @Test
  void createLocksCapacityAndDoesNotTrustClientPaymentStatus() {
    when(tiers.findByIdForUpdate(tier.getId())).thenReturn(Optional.of(tier));
    when(orders.save(any(TicketOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

    TicketOrderResponse order = service.create(
      new OrderRequest(tier.getId(), 2, TicketStatus.PAID, "client-controlled"),
      attendee
    );

    assertEquals(TicketStatus.UNPAID, order.status());
    assertEquals(2, order.quantity());
    assertEquals(3, tier.getSoldCount());
    assertEquals(15000, order.tier().priceInCentavos());
    assertNotNull(order.ticketUuid());
    verify(tiers).findByIdForUpdate(tier.getId());
  }

  @Test
  void createRejectsQuantityThatWouldExceedCapacity() {
    when(tiers.findByIdForUpdate(tier.getId())).thenReturn(Optional.of(tier));

    ResponseStatusException conflict = assertThrows(ResponseStatusException.class, () -> service.create(
      new OrderRequest(tier.getId(), 3, null, null),
      attendee
    ));

    assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
    assertTrue(conflict.getReason().contains("Only 2 tickets remain"));
    assertEquals(1, tier.getSoldCount());
    verify(orders, never()).save(any(TicketOrder.class));
  }

  @Test
  void attendeeCanMakeSeparateReservationsForTheSameTier() {
    when(tiers.findByIdForUpdate(tier.getId())).thenReturn(Optional.of(tier));
    when(orders.save(any(TicketOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

    TicketOrderResponse first = service.create(new OrderRequest(tier.getId(), 1, null, null), attendee);
    TicketOrderResponse second = service.create(new OrderRequest(tier.getId(), 1, null, null), attendee);

    assertNotEquals(first.ticketUuid(), second.ticketUuid());
    assertEquals(3, tier.getSoldCount());
    verify(orders, org.mockito.Mockito.times(2)).save(any(TicketOrder.class));
  }

  @Test
  void freeTierOrdersAreImmediatelyPaidWithoutGatewayCheckout() {
    tier.setPriceInCentavos(0);
    when(tiers.findByIdForUpdate(tier.getId())).thenReturn(Optional.of(tier));
    when(orders.save(any(TicketOrder.class))).thenAnswer(invocation -> invocation.getArgument(0));

    TicketOrderResponse order = service.create(
      new OrderRequest(tier.getId(), 1, null, null),
      attendee
    );

    assertEquals(TicketStatus.PAID, order.status());
    assertEquals("FREE", order.paymentReference());
    assertNotNull(order.paidAt());
  }

  @Test
  void attendeeOnlyLoadsTheirOwnTicketOrders() {
    when(orders.findByAttendee_Id(attendee.getId())).thenReturn(List.of());

    assertTrue(service.findAll(attendee).isEmpty());

    verify(orders).findByAttendee_Id(attendee.getId());
    verify(orders, never()).findByTier_Event_Organizer_Id(attendee.getId());
    verify(orders, never()).findAll();
  }

  @Test
  void verifyMarksPaidTicketUsedExactlyOnce() {
    User admin = new User();
    admin.setRole(Role.SUPER_ADMIN);
    TicketOrder order = new TicketOrder();
    order.setAttendee(attendee);
    order.setTier(tier);
    order.setStatus(TicketStatus.PAID);
    UUID ticketUuid = order.getTicketUuid();

    when(orders.findByTicketUuidForUpdate(ticketUuid)).thenReturn(Optional.of(order));
    when(orders.save(order)).thenReturn(order);

    TicketOrderResponse verified = service.verify(ticketUuid, admin);

    assertEquals(TicketStatus.USED, verified.status());
    assertNotNull(verified.usedAt());
    verify(orders).findByTicketUuidForUpdate(ticketUuid);
  }
}
