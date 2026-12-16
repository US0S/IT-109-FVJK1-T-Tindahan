package com.campus.events;

import com.campus.events.model.*;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.TicketTierRepository;
import com.campus.events.repository.UserRepository;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DataInitializer implements ApplicationRunner {
  private final UserRepository users;
  private final CampusEventRepository events;
  private final TicketTierRepository tiers;
  private final PasswordEncoder passwordEncoder;
  private final boolean enabled;
  private final String superAdminPassword;
  private final String organizerPassword;
  private final String attendeePassword;

  public DataInitializer(
    UserRepository users,
    CampusEventRepository events,
    TicketTierRepository tiers,
    PasswordEncoder passwordEncoder,
    @Value("${app.seed.enabled:true}") boolean enabled,
    @Value("${app.seed.password.super-admin:}") String superAdminPassword,
    @Value("${app.seed.password.organizer:}") String organizerPassword,
    @Value("${app.seed.password.attendee:}") String attendeePassword
  ) {
    this.users = users;
    this.events = events;
    this.tiers = tiers;
    this.passwordEncoder = passwordEncoder;
    this.enabled = enabled;
    this.superAdminPassword = superAdminPassword;
    this.organizerPassword = organizerPassword;
    this.attendeePassword = attendeePassword;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (!enabled) return;
    User superAdmin = users.findByUsername("super_admin").orElseGet(() -> {
      User user = new User();
      user.setUsername("super_admin");
      user.setEmail("super.admin@campus.edu");
      user.setPassword(passwordEncoder.encode(requiredPassword(superAdminPassword, "SEED_SUPER_ADMIN_PASSWORD")));
      user.setRole(Role.SUPER_ADMIN);
      user.setEmailVerified(true);
      return users.save(user);
    });
    if (superAdmin.getEmail() == null) {
      superAdmin.setEmail("super.admin@campus.edu");
      users.save(superAdmin);
    }

    User organizer = users.findByUsername("event_organizer").orElseGet(() -> {
      User user = new User();
      user.setUsername("event_organizer");
      user.setEmail("organizer@campus.edu");
      user.setPassword(passwordEncoder.encode(requiredPassword(organizerPassword, "SEED_ORGANIZER_PASSWORD")));
      user.setRole(Role.EVENT_ORGANIZER);
      user.setEmailVerified(true);
      return users.save(user);
    });
    if (organizer.getEmail() == null) {
      organizer.setEmail("organizer@campus.edu");
      users.save(organizer);
    }

    User attendee = users.findByUsername("campus_attendee").orElseGet(() -> {
      User user = new User();
      user.setUsername("campus_attendee");
      user.setEmail("attendee@campus.edu");
      user.setPassword(passwordEncoder.encode(requiredPassword(attendeePassword, "SEED_ATTENDEE_PASSWORD")));
      user.setRole(Role.ATTENDEE);
      user.setEmailVerified(true);
      return users.save(user);
    });
    if (attendee.getEmail() == null) {
      attendee.setEmail("attendee@campus.edu");
      users.save(attendee);
    }
    superAdmin.setEmailVerified(true);
    organizer.setEmailVerified(true);
    attendee.setEmailVerified(true);

    if (events.count() == 0) {
      CampusEvent event = new CampusEvent();
      event.setTitle("University Intramurals 2026");
      event.setDescription("University-wide intramural sports and campus celebration.");
      event.setVenue("University Gymnasium");
      event.setStartAt(Instant.parse("2026-12-10T08:00:00Z"));
      event.setEndAt(Instant.parse("2026-12-12T18:00:00Z"));
      event.setStatus(EventStatus.PUBLISHED);
      event.setOrganizer(organizer);
      event = events.save(event);

      TicketTier general = new TicketTier();
      general.setEvent(event);
      general.setName("General Admission");
      general.setPriceInCentavos(15000);
      general.setCapacity(500);
      tiers.save(general);

      TicketTier vip = new TicketTier();
      vip.setEvent(event);
      vip.setName("VIP");
      vip.setPriceInCentavos(30000);
      vip.setCapacity(100);
      tiers.save(vip);
    }
  }

  private String requiredPassword(String password, String variableName) {
    if (password == null || password.isBlank()) {
      throw new IllegalStateException(variableName + " must be set when demo seeding is enabled");
    }
    return password;
  }
}
