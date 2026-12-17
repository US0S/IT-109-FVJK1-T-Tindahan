package com.campus.events;

import com.campus.events.model.*;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.PasswordResetRequestRepository;
import com.campus.events.repository.TicketTierRepository;
import com.campus.events.repository.UserRepository;
import java.time.Instant;
import java.util.List;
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
  private final PasswordResetRequestRepository passwordResetRequests;
  private final PasswordEncoder passwordEncoder;
  private final boolean enabled;
  private final String superAdminPassword;
  private final String organizerPassword;
  private final String attendeePassword;

  public DataInitializer(
    UserRepository users,
    CampusEventRepository events,
    TicketTierRepository tiers,
    PasswordResetRequestRepository passwordResetRequests,
    PasswordEncoder passwordEncoder,
    @Value("${app.seed.enabled:true}") boolean enabled,
    @Value("${app.seed.password.super-admin:}") String superAdminPassword,
    @Value("${app.seed.password.organizer:}") String organizerPassword,
    @Value("${app.seed.password.attendee:}") String attendeePassword
  ) {
    this.users = users;
    this.events = events;
    this.tiers = tiers;
    this.passwordResetRequests = passwordResetRequests;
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
    User superAdmin = seedUser("super_admin", "super.admin@campus.edu", Role.SUPER_ADMIN,
      superAdminPassword, "SEED_SUPER_ADMIN_PASSWORD");
    seedUser("super_admin_2", "super.admin2@campus.edu", Role.SUPER_ADMIN,
      superAdminPassword, "SEED_SUPER_ADMIN_PASSWORD");
    seedUser("super_admin_3", "super.admin3@campus.edu", Role.SUPER_ADMIN,
      superAdminPassword, "SEED_SUPER_ADMIN_PASSWORD");

    List<User> organizers = List.of(
      seedUser("event_organizer", "organizer@campus.edu", Role.EVENT_ORGANIZER,
        organizerPassword, "SEED_ORGANIZER_PASSWORD"),
      seedUser("event_organizer_2", "organizer2@campus.edu", Role.EVENT_ORGANIZER,
        organizerPassword, "SEED_ORGANIZER_PASSWORD"),
      seedUser("event_organizer_3", "organizer3@campus.edu", Role.EVENT_ORGANIZER,
        organizerPassword, "SEED_ORGANIZER_PASSWORD")
    );

    User attendee = seedUser("campus_attendee", "attendee@campus.edu", Role.ATTENDEE,
      attendeePassword, "SEED_ATTENDEE_PASSWORD");
    User attendee2 = seedUser("campus_attendee_2", "attendee2@campus.edu", Role.ATTENDEE,
      attendeePassword, "SEED_ATTENDEE_PASSWORD");
    seedUser("campus_attendee_3", "attendee3@campus.edu", Role.ATTENDEE,
      attendeePassword, "SEED_ATTENDEE_PASSWORD");

    seedEventIfMissing(organizers.get(0), "University Intramurals 2026",
      "University-wide intramural sports and campus celebration.",
      "University Gymnasium", "2026-12-10T08:00:00Z", "2026-12-12T18:00:00Z",
      "SPORTS_RECREATION");
    seedEventIfMissing(organizers.get(1), "Campus Arts Festival 2026",
      "Student performances, installations, and creative workshops.",
      "Campus Arts Center", "2026-11-18T09:00:00Z", "2026-11-18T20:00:00Z",
      "ARTS_CULTURE");
    seedEventIfMissing(organizers.get(2), "Student Leadership Summit 2026",
      "A campus-wide summit for student leaders and organizations.",
      "University Conference Hall", "2026-10-22T08:30:00Z", "2026-10-22T17:00:00Z",
      "LEADERSHIP");
    seedPasswordResetExamples(superAdmin, attendee, attendee2);
  }

  private void seedPasswordResetExamples(User reviewer, User attendee, User completedUser) {
    if (passwordResetRequests.count() > 0) return;
    Instant now = Instant.now();

    PasswordResetRequest pending = new PasswordResetRequest();
    pending.setUser(attendee);
    pending.setEmail(attendee.getEmail());
    pending.setReason("Demo request: unable to access the account password.");
    pending.setStatus(PasswordResetRequestStatus.PENDING);
    passwordResetRequests.save(pending);

    PasswordResetRequest completed = new PasswordResetRequest();
    completed.setUser(completedUser);
    completed.setEmail(completedUser.getEmail());
    completed.setReason("Demo request: password recovery was completed.");
    completed.setStatus(PasswordResetRequestStatus.COMPLETED);
    completed.setReviewedBy(reviewer);
    completed.setReviewNotes("Demo request marked complete.");
    completed.setReviewedAt(now.minusSeconds(3600));
    completed.setCompletedAt(now.minusSeconds(1800));
    passwordResetRequests.save(completed);
  }

  private User seedUser(String username, String email, Role role, String password, String variableName) {
    User user = users.findByUsername(username).orElseGet(() -> {
      User created = new User();
      created.setUsername(username);
      created.setEmail(email);
      created.setPassword(passwordEncoder.encode(requiredPassword(password, variableName)));
      created.setRole(role);
      created.setEmailVerified(true);
      return created;
    });
    if (user.getEmail() == null) user.setEmail(email);
    user.setEmailVerified(true);
    return users.save(user);
  }

  private void seedEventIfMissing(
    User organizer,
    String title,
    String description,
    String venue,
    String startAt,
    String endAt,
    String category
  ) {
    if (!events.findByOrganizer_Id(organizer.getId()).isEmpty()) return;

    CampusEvent event = new CampusEvent();
    event.setTitle(title);
    event.setDescription(description);
    event.setVenue(venue);
    event.setCategory(category);
    event.setStartAt(Instant.parse(startAt));
    event.setEndAt(Instant.parse(endAt));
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

  private String requiredPassword(String password, String variableName) {
    if (password == null || password.isBlank()) {
      throw new IllegalStateException(variableName + " must be set when demo seeding is enabled");
    }
    return password;
  }

  private String requiredPassword(String password, String variableName) {
    if (password == null || password.isBlank()) {
      throw new IllegalStateException(variableName + " must be set when demo seeding is enabled");
    }
    return password;
  }
}
