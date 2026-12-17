package com.campus.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.campus.events.model.EventStatus;
import com.campus.events.model.Role;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.PasswordResetRequestRepository;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.repository.UserRepository;
import com.campus.events.service.CampusEventService;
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

  @Autowired
  private PasswordResetRequestRepository passwordResetRequests;

  @Autowired
  private CampusEventService eventService;

  @Test
  void seedsUsefulOwnedEventsForEveryOrganizerAndRemainsIdempotent() throws Exception {
    assertEquals(9, users.count());
    assertEquals(2, passwordResetRequests.count());
    assertTrue(events.findByTitle("University Intramurals 2026").isPresent());

    for (String username : new String[] {
      "event_organizer",
      "event_organizer_2",
      "event_organizer_3"
    }) {
      var organizer = users.findByUsername(username).orElseThrow();
      assertEquals(Role.EVENT_ORGANIZER, organizer.getRole());
      assertFalse(events.findByOrganizer_Id(organizer.getId()).isEmpty(), username + " must own events");
    }

    long eventCount = events.count();
    long orderCount = orders.count();
    long resetRequestCount = passwordResetRequests.count();
    initializer.run(new DefaultApplicationArguments(new String[0]));

    assertEquals(eventCount, events.count());
    assertEquals(orderCount, orders.count());
    assertEquals(resetRequestCount, passwordResetRequests.count());
  }

  @Test
  void rejectionNotesAreReturnedAndClearedWhenAnEventIsApproved() {
    var event = events.findByTitle("University Intramurals 2026").orElseThrow();

    var rejected = eventService.setStatus(
      event.getId(),
      EventStatus.REJECTED,
      "Please update the event schedule."
    );
    assertEquals("Please update the event schedule.", rejected.rejectionReason());
    assertEquals("Please update the event schedule.",
      events.findById(event.getId()).orElseThrow().getRejectionReason());

    var approved = eventService.setStatus(event.getId(), EventStatus.PUBLISHED, null);
    assertNull(approved.rejectionReason());
    assertNull(events.findById(event.getId()).orElseThrow().getRejectionReason());
  }
}
