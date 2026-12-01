package com.campus.events.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.campus.events.repository.UserRepository;
import com.campus.events.service.XenditClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
  "spring.datasource.url=jdbc:h2:mem:payments;DB_CLOSE_DELAY=-1",
  "spring.datasource.driver-class-name=org.h2.Driver",
  "spring.datasource.username=sa",
  "spring.datasource.password=",
  "spring.jpa.hibernate.ddl-auto=create-drop",
  "spring.flyway.enabled=false",
  "jwt.secret=0123456789abcdef0123456789abcdef",
  "app.frontend-url=https://frontend.test",
  "app.seed.enabled=false",
  "xendit.callback-token=test-callback-token"
})
@AutoConfigureMockMvc
class PaymentFlowTest {
  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper objectMapper;

  @Autowired
  private UserRepository users;

  @Autowired
  private CampusEventRepository events;

  @Autowired
  private TicketTierRepository tiers;

  @Autowired
  private TicketOrderRepository orders;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @Autowired
  private StubXenditClient xendit;

  @Test
  void onlyVerifiedXenditSessionCanSettleAnOrder() throws Exception {
    User attendee = new User();
    attendee.setUsername("checkout_attendee");
    attendee.setEmail("checkout.attendee@campus.test");
    attendee.setPassword(passwordEncoder.encode("TestPassword1!"));
    attendee.setRole(Role.ATTENDEE);
    attendee.setEmailVerified(true);
    attendee = users.saveAndFlush(attendee);

    CampusEvent event = new CampusEvent();
    event.setTitle("Checkout event");
    event.setDescription("Payment test");
    event.setVenue("Main Hall");
    event.setStatus(EventStatus.PUBLISHED);
    event.setOrganizer(attendee);
    event = events.saveAndFlush(event);

    TicketTier tier = new TicketTier();
    tier.setEvent(event);
    tier.setName("General");
    tier.setPriceInCentavos(15000);
    tier.setCapacity(5);
    tier.setSoldCount(2);
    tier = tiers.saveAndFlush(tier);

    TicketOrder order = new TicketOrder();
    order.setAttendee(attendee);
    order.setTier(tier);
    order.setQuantity(2);
    order.setStatus(TicketStatus.UNPAID);
    order = orders.saveAndFlush(order);

    MvcResult login = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of(
          "email", attendee.getEmail(),
          "password", "TestPassword1!"
        ))))
      .andExpect(status().isOk())
      .andReturn();
    String jwt = objectMapper.readTree(login.getResponse().getContentAsString())
      .path("accessToken").asText();

    MvcResult checkout = mockMvc.perform(post("/api/payments/checkout")
        .cookie(new Cookie("campus_session", jwt))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of(
          "orderIds", new String[] {order.getId().toString()},
          "contactName", "Campus Attendee"
        ))))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.status").value("PENDING"))
      .andExpect(jsonPath("$.amountInCentavos").value(30000))
      .andReturn();
    assertEquals(new BigDecimal("300.00"), xendit.lastRequest.amount());
    assertEquals(new BigDecimal("150.00"), xendit.lastRequest.items().get(0).netUnitAmount());
    assertEquals("Campus", xendit.lastRequest.customer().individualDetail().givenNames());
    assertEquals("Attendee", xendit.lastRequest.customer().individualDetail().surname());
    String referenceId = objectMapper.readTree(checkout.getResponse().getContentAsString())
      .path("referenceId").asText();
    assertEquals(
      "campus" + referenceId.replace("-", ""),
      xendit.lastRequest.customer().referenceId()
    );
    mockMvc.perform(get("/api/ticket-orders").cookie(new Cookie("campus_session", jwt)))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$[0].pendingCheckout.referenceId").value(referenceId))
      .andExpect(jsonPath("$[0].pendingCheckout.checkoutUrl").value("https://checkout.test/session"));
    String returnUrl = "https://frontend.test/payment/processing?referenceId=" + referenceId;
    assertEquals(returnUrl, xendit.lastRequest.successReturnUrl());
    assertEquals(returnUrl, xendit.lastRequest.cancelReturnUrl());

    xendit.enqueue(
      new XenditClient.SessionResponse(
        xendit.lastSessionId(), "https://checkout.test/session", referenceId,
        new BigDecimal("299.99"), "PHP", "COMPLETED", "payment_test", Instant.now()
      ),
      new XenditClient.SessionResponse(
        xendit.lastSessionId(), "https://checkout.test/session", referenceId,
        new BigDecimal("300.00"), "PHP", "COMPLETED", "payment_test", Instant.now()
      )
    );

    String webhook = objectMapper.writeValueAsString(Map.of(
      "id", "event-test-1",
      "event", "payment_session.completed",
      "data", Map.of("payment_session_id", xendit.lastSessionId())
    ));
    mockMvc.perform(post("/api/webhooks/xendit")
        .header("x-callback-token", "test-callback-token")
        .contentType(MediaType.APPLICATION_JSON)
        .content(webhook))
      .andExpect(status().isBadGateway());
    assertEquals(TicketStatus.UNPAID, orders.findById(order.getId()).orElseThrow().getStatus());

    mockMvc.perform(post("/api/webhooks/xendit")
        .header("x-callback-token", "test-callback-token")
        .contentType(MediaType.APPLICATION_JSON)
        .content(webhook))
      .andExpect(status().isAccepted())
      .andExpect(jsonPath("$.processed").value(true));
    assertEquals(TicketStatus.PAID, orders.findById(order.getId()).orElseThrow().getStatus());
  }

  @Test
  void completedLegacyCentavoAmountIsMarkedForRefundReview() throws Exception {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    User attendee = new User();
    attendee.setUsername("legacy_" + suffix);
    attendee.setEmail("legacy." + suffix + "@campus.test");
    attendee.setPassword(passwordEncoder.encode("TestPassword1!"));
    attendee.setRole(Role.ATTENDEE);
    attendee.setEmailVerified(true);
    attendee = users.saveAndFlush(attendee);

    CampusEvent event = new CampusEvent();
    event.setTitle("Legacy amount checkout");
    event.setDescription("Legacy amount recovery test");
    event.setVenue("Main Hall");
    event.setStatus(EventStatus.PUBLISHED);
    event.setOrganizer(attendee);
    event = events.saveAndFlush(event);

    TicketTier tier = new TicketTier();
    tier.setEvent(event);
    tier.setName("General");
    tier.setPriceInCentavos(15000);
    tier.setCapacity(1);
    tier.setSoldCount(1);
    tier = tiers.saveAndFlush(tier);

    TicketOrder order = new TicketOrder();
    order.setAttendee(attendee);
    order.setTier(tier);
    order.setQuantity(1);
    order.setStatus(TicketStatus.UNPAID);
    order = orders.saveAndFlush(order);

    MvcResult login = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of(
          "email", attendee.getEmail(),
          "password", "TestPassword1!"
        ))))
      .andExpect(status().isOk())
      .andReturn();
    String jwt = objectMapper.readTree(login.getResponse().getContentAsString())
      .path("accessToken").asText();

    MvcResult checkout = mockMvc.perform(post("/api/payments/checkout")
        .cookie(new Cookie("campus_session", jwt))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of(
          "orderIds", new String[] {order.getId().toString()}
        ))))
      .andExpect(status().isOk())
      .andReturn();
    String referenceId = objectMapper.readTree(checkout.getResponse().getContentAsString())
      .path("referenceId").asText();
    String sessionId = xendit.lastSessionId();
    xendit.enqueue(new XenditClient.SessionResponse(
      sessionId, "https://checkout.test/session", referenceId,
      new BigDecimal("15000.00"), "PHP", "COMPLETED", "payment_legacy", Instant.now()
    ));

    mockMvc.perform(post("/api/payments/" + referenceId + "/sync")
        .cookie(new Cookie("campus_session", jwt)))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.status").value("REFUND_REQUIRED"));
    assertEquals(TicketStatus.PAID, orders.findById(order.getId()).orElseThrow().getStatus());
  }

  @Test
  void verifiedExpiredSessionCancelsOrdersAndReleasesCapacityOnce() throws Exception {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    User attendee = new User();
    attendee.setUsername("expired_" + suffix);
    attendee.setEmail("expired." + suffix + "@campus.test");
    attendee.setPassword(passwordEncoder.encode("TestPassword1!"));
    attendee.setRole(Role.ATTENDEE);
    attendee.setEmailVerified(true);
    attendee = users.saveAndFlush(attendee);

    CampusEvent event = new CampusEvent();
    event.setTitle("Expiring checkout");
    event.setDescription("Payment expiry test");
    event.setVenue("Main Hall");
    event.setStatus(EventStatus.PUBLISHED);
    event.setOrganizer(attendee);
    event = events.saveAndFlush(event);

    TicketTier tier = new TicketTier();
    tier.setEvent(event);
    tier.setName("General");
    tier.setPriceInCentavos(10000);
    tier.setCapacity(1);
    tier.setSoldCount(1);
    tier = tiers.saveAndFlush(tier);

    TicketOrder order = new TicketOrder();
    order.setAttendee(attendee);
    order.setTier(tier);
    order.setQuantity(1);
    order.setStatus(TicketStatus.UNPAID);
    order = orders.saveAndFlush(order);

    MvcResult login = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of(
          "email", attendee.getEmail(),
          "password", "TestPassword1!"
        ))))
      .andExpect(status().isOk())
      .andReturn();
    String jwt = objectMapper.readTree(login.getResponse().getContentAsString())
      .path("accessToken").asText();
    MvcResult checkout = mockMvc.perform(post("/api/payments/checkout")
        .cookie(new Cookie("campus_session", jwt))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("orderIds", new String[] {order.getId().toString()}))))
      .andExpect(status().isOk())
      .andReturn();
    String referenceId = objectMapper.readTree(checkout.getResponse().getContentAsString())
      .path("referenceId").asText();
    String sessionId = xendit.lastSessionId();
    XenditClient.SessionResponse expired = new XenditClient.SessionResponse(
      sessionId, "https://checkout.test/session", referenceId,
      new BigDecimal("100.00"), "PHP", "EXPIRED", null, Instant.now()
    );
    xendit.enqueue(expired, expired);
    String webhook = objectMapper.writeValueAsString(Map.of(
      "id", "event-expired-" + suffix,
      "event", "payment_session.expired",
      "data", Map.of("payment_session_id", sessionId)
    ));

    for (int attempt = 0; attempt < 2; attempt++) {
      mockMvc.perform(post("/api/webhooks/xendit")
          .header("x-callback-token", "test-callback-token")
          .contentType(MediaType.APPLICATION_JSON)
          .content(webhook))
        .andExpect(status().isAccepted());
    }

    assertEquals(TicketStatus.CANCELLED, orders.findById(order.getId()).orElseThrow().getStatus());
    assertEquals(0, tiers.findById(tier.getId()).orElseThrow().getSoldCount());
  }

  @TestConfiguration
  static class PaymentTestConfiguration {
    @Bean
    @Primary
    StubXenditClient stubXenditClient(org.springframework.web.client.RestClient.Builder builder) {
      return new StubXenditClient(builder);
    }
  }

  static class StubXenditClient extends XenditClient {
    private XenditClient.SessionResponse[] sessionResponses = new XenditClient.SessionResponse[0];
    private int nextResponse;
    private int createdSessions;
    private String lastSessionId;
    private CreateSessionRequest lastRequest;

    StubXenditClient(org.springframework.web.client.RestClient.Builder builder) {
      super(builder, "https://api.xendit.co", "");
    }

    @Override
    public SessionResponse createSession(CreateSessionRequest request) {
      lastRequest = request;
      lastSessionId = "ps_test_session_" + ++createdSessions;
      return new SessionResponse(
        lastSessionId,
        "https://checkout.test/session",
        request.referenceId(),
        request.amount(),
        "PHP",
        "ACTIVE",
        null,
        Instant.now().plusSeconds(900)
      );
    }

    @Override
    public SessionResponse getSession(String sessionId) {
      return sessionResponses[nextResponse++];
    }

    void enqueue(SessionResponse... responses) {
      sessionResponses = responses;
      nextResponse = 0;
    }

    String lastSessionId() {
      return lastSessionId;
    }
  }
}
