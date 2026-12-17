package com.campus.events.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.campus.events.model.CampusEvent;
import com.campus.events.model.EventStatus;
import com.campus.events.model.Role;
import com.campus.events.model.TicketOrder;
import com.campus.events.model.TicketStatus;
import com.campus.events.model.TicketTier;
import com.campus.events.model.User;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.repository.TicketTierRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrganizerSalesReportServiceTest {
  @Mock private CampusEventRepository events;
  @Mock private TicketTierRepository tiers;
  @Mock private TicketOrderRepository orders;
  @InjectMocks private OrganizerSalesReportService service;

  @Test
  void detailedReportUsesSavedOrderPricesAndKeepsOrganizerScope() {
    UUID organizerId = UUID.randomUUID();
    User organizer = new User();
    organizer.setId(organizerId);
    organizer.setRole(Role.EVENT_ORGANIZER);
    User attendee = new User();
    attendee.setId(UUID.randomUUID());
    attendee.setUsername("attendee");

    CampusEvent event = new CampusEvent();
    event.setId(UUID.randomUUID());
    event.setTitle("Campus Forum");
    event.setStatus(EventStatus.PUBLISHED);
    event.setOrganizer(organizer);

    TicketTier tier = new TicketTier();
    tier.setId(UUID.randomUUID());
    tier.setEvent(event);
    tier.setName("General");
    tier.setPriceInCentavos(9000);
    tier.setCapacity(20);

    TicketOrder paidOrder = order(attendee, tier, TicketStatus.PAID, 2, 1250);
    TicketOrder unpaidOrder = order(attendee, tier, TicketStatus.UNPAID, 1, 9000);
    when(events.findByOrganizer_Id(organizerId)).thenReturn(List.of(event));
    when(tiers.findByEvent_IdIn(List.of(event.getId()))).thenReturn(List.of(tier));
    when(orders.findByTier_Event_Organizer_Id(organizerId)).thenReturn(List.of(paidOrder, unpaidOrder));

    var report = service.details(organizer, null, null, null).get(0);

    assertEquals(2500, report.revenueInCentavos());
    assertEquals(3, report.reservedTickets());
    assertEquals(2, report.paidTickets());
    assertEquals(0, report.usedTickets());
    assertEquals(2500, report.tiers().get(0).revenueInCentavos());
    verify(events).findByOrganizer_Id(organizerId);
  }

  private TicketOrder order(
    User attendee,
    TicketTier tier,
    TicketStatus status,
    int quantity,
    int savedUnitPrice
  ) {
    TicketOrder order = new TicketOrder();
    order.setAttendee(attendee);
    order.setTier(tier);
    order.setStatus(status);
    order.setQuantity(quantity);
    order.setUnitPriceInCentavos(savedUnitPrice);
    if (status == TicketStatus.PAID || status == TicketStatus.USED) {
      order.setPaidAt(Instant.parse("2026-10-10T12:00:00Z"));
    }
    return order;
  }
}
