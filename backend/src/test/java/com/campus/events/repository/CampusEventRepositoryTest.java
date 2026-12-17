package com.campus.events.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.events.model.CampusEvent;
import com.campus.events.model.EventStatus;
import com.campus.events.model.Role;
import com.campus.events.model.TicketOrder;
import com.campus.events.model.TicketStatus;
import com.campus.events.model.TicketTier;
import com.campus.events.model.User;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest(properties = {
  "spring.datasource.url=jdbc:h2:mem:events;DB_CLOSE_DELAY=-1",
  "spring.datasource.driver-class-name=org.h2.Driver",
  "spring.datasource.username=sa",
  "spring.datasource.password=",
  "spring.jpa.hibernate.ddl-auto=create-drop",
  "spring.flyway.enabled=false"
})
class CampusEventRepositoryTest {
  @Autowired
  private CampusEventRepository events;

  @Autowired
  private UserRepository users;

  @Autowired
  private TicketTierRepository tiers;

  @Autowired
  private TicketOrderRepository orders;

  @Test
  void salesReportAggregatesOnlyPaidAndUsedOrders() {
    User organizer = new User();
    organizer.setUsername("organizer");
    organizer.setPassword("test-password");
    organizer.setRole(Role.EVENT_ORGANIZER);
    organizer = users.save(organizer);

    CampusEvent event = new CampusEvent();
    event.setTitle("Campus event");
    event.setDescription("Description");
    event.setVenue("Main hall");
    event.setStatus(EventStatus.PUBLISHED);
    event.setOrganizer(organizer);
    event = events.save(event);

    TicketTier tier = new TicketTier();
    tier.setEvent(event);
    tier.setName("General");
    tier.setPriceInCentavos(15000);
    tier.setCapacity(10);
    tier = tiers.save(tier);

    TicketOrder paidOrder = saveOrder(tier, TicketStatus.PAID, 2);
    saveOrder(tier, TicketStatus.USED, 1);
    saveOrder(tier, TicketStatus.UNPAID, 4);

    TicketTier highValueTier = new TicketTier();
    highValueTier.setEvent(event);
    highValueTier.setName("High value");
    highValueTier.setPriceInCentavos(50000);
    highValueTier.setCapacity(50000);
    highValueTier = tiers.save(highValueTier);
    saveOrder(highValueTier, TicketStatus.PAID, 50000);

    List<CampusEventRepository.SalesReportRow> report = events.findSalesReportRows();

    assertEquals(1, report.size());
    assertEquals(2500045000L, report.get(0).getRevenueInCentavos());
    assertTrue(tiers.findByIdForUpdate(tier.getId()).isPresent());
    assertTrue(orders.findByTicketUuidForUpdate(paidOrder.getTicketUuid()).isPresent());
  }

  private TicketOrder saveOrder(TicketTier tier, TicketStatus status, int quantity) {
    TicketOrder order = new TicketOrder();
    User attendee = new User();
    attendee.setUsername("attendee_" + UUID.randomUUID().toString().substring(0, 8));
    attendee.setPassword("test-password");
    attendee.setRole(Role.ATTENDEE);
    order.setAttendee(users.save(attendee));
    order.setTier(tier);
    order.setStatus(status);
    order.setQuantity(quantity);
    order.setUnitPriceInCentavos(tier.getPriceInCentavos());
    return orders.save(order);
  }
}
