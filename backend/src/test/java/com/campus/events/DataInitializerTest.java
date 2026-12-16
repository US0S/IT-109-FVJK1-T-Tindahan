package com.campus.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.events.model.Role;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
  "spring.datasource.url=jdbc:h2:mem:seeder;DB_CLOSE_DELAY=-1",
  "spring.datasource.driver-class-name=org.h2.Driver",
  "spring.datasource.username=sa",
  "spring.datasource.password=",
  "spring.jpa.hibernate.ddl-auto=create-drop",
  "spring.flyway.enabled=false",
  "jwt.secret=0123456789abcdef0123456789abcdef",
  "app.seed.enabled=true",
  "app.seed.password.super-admin=SeedAdmin123!",
  "app.seed.password.organizer=SeedOrganizer123!",
  "app.seed.password.attendee=SeedAttendee123!"
})
class DataInitializerTest {
  @Autowired
  private DataInitializer initializer;

  @Autowired
  private UserRepository users;

  @Autowired
  private CampusEventRepository events;

  @Autowired
  private TicketOrderRepository orders;

  @Test
  void seedsUsefulOwnedEventsForEveryOrganizerAndRemainsIdempotent() throws Exception {
    assertEquals(9, users.count());
    assertTrue(events.findByTitle("University Intramurals 2026").isPresent());

    for (String username : new String[] {"event_organizer", "organizer_usg", "organizer_lco"}) {
      var organizer = users.findByUsername(username).orElseThrow();
      assertEquals(Role.EVENT_ORGANIZER, organizer.getRole());
      assertFalse(events.findByOrganizer_Id(organizer.getId()).isEmpty(), username + " must own events");
      assertFalse(
        orders.findByTier_Event_Organizer_Id(organizer.getId()).isEmpty(),
        username + " must have sample ticket activity"
      );
    }

    long eventCount = events.count();
    long orderCount = orders.count();
    initializer.run(new DefaultApplicationArguments(new String[0]));

    assertEquals(eventCount, events.count());
    assertEquals(orderCount, orders.count());
    assertTrue(orders.findByTicketUuid(java.util.UUID.fromString("1a9d05fa-6f55-4bb1-b21e-12ca02f04a01")).isPresent());
  }
}
