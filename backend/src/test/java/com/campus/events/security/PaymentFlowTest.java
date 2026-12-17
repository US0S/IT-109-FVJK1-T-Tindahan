package com.campus.events.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campus.events.model.CampusEvent;
import com.campus.events.model.EventStatus;
import com.campus.events.model.PaymentProviderType;
import com.campus.events.model.Role;
import com.campus.events.model.TicketOrder;
import com.campus.events.model.TicketStatus;
import com.campus.events.model.TicketTier;
import com.campus.events.model.User;
import com.campus.events.repository.CampusEventRepository;
import com.campus.events.repository.PaymentSessionRepository;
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
  "app.frontend-url=http://127.0.0.1:3000",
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
  private PaymentSessionRepository sessions;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @Autowired
  private StubXenditClient xendit;

  @Test
  void onlyVerifiedXenditInvoiceCanSettleAnOrder() throws Exception {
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
    order.setUnitPriceInCentavos(tier.getPriceInCentavos());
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
      .andExpect(jsonPath("$.status").value("PENDING"))
      .andExpect(jsonPath("$.amountInCentavos").value(30000))
      .andReturn();
    assertEquals(new BigDecimal("300.00"), xendit.lastInvoiceRequest.amount());
    assertEquals(attendee.getEmail(), xendit.lastInvoiceRequest.payerEmail());
    assertEquals("Campus event ticket purchase", xendit.lastInvoiceRequest.description());
    String referenceId = objectMapper.readTree(checkout.getResponse().getContentAsString())
      .path("referenceId").asText();
    mockMvc.perform(get("/api/ticket-orders").cookie(new Cookie("campus_session", jwt)))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$[0].pendingCheckout.referenceId").value(referenceId))
      .andExpect(jsonPath("$[0].pendingCheckout.checkoutUrl").value("https://checkout.test/invoice"));
    String successUrl = "http://127.0.0.1:3000/payment/processing?referenceId=" + referenceId;
    String cancelUrl = "http://127.0.0.1:3000/checkout?payment=cancelled&referenceId=" + referenceId;
    assertEquals(successUrl, xendit.lastInvoiceRequest.successRedirectUrl());
    assertEquals(cancelUrl, xendit.lastInvoiceRequest.failureRedirectUrl());

    xendit.enqueueInvoices(
      new XenditClient.InvoiceResponse(
        xendit.lastInvoiceId(), "https://checkout.test/invoice", referenceId,
        new BigDecimal("299.99"), "PHP", "PAID", "payment_test", Instant.now()
      ),
      new XenditClient.InvoiceResponse(
        xendit.lastInvoiceId(), "https://checkout.test/invoice", referenceId,
        new BigDecimal("300.00"), "PHP", "PAID", "payment_test", Instant.now()
      ),
      new XenditClient.InvoiceResponse(
        xendit.lastInvoiceId(), "https://checkout.test/invoice", referenceId,
        new BigDecimal("300.00"), "PHP", "PAID", "payment_test", Instant.now()
      )
    );

    String webhook = objectMapper.writeValueAsString(Map.of(
      "id", xendit.lastInvoiceId(),
      "external_id", referenceId,
      "status", "PAID",
      "amount", new BigDecimal("300.00"),
      "currency", "PHP"
    ));
    mockMvc.perform(post("/api/webhooks/xendit")
        .header("x-callback-token", "test-callback-token")
        .contentType(MediaType.APPLICATION_JSON)
        .content(webhook))
      .andExpect(status().isBadGateway());
    assertEquals(TicketStatus.UNPAID, orders.findById(order.getId()).orElseThrow().getStatus());

    mockMvc.perform(post("/api/payments/" + referenceId + "/sync")
        .cookie(new Cookie("campus_session", jwt)))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.status").value("PAID"));
    assertEquals(TicketStatus.PAID, orders.findById(order.getId()).orElseThrow().getStatus());

    mockMvc.perform(post("/api/webhooks/xendit")
        .header("x-callback-token", "test-callback-token")
        .contentType(MediaType.APPLICATION_JSON)
        .content(webhook))
      .andExpect(status().isAccepted())
      .andExpect(jsonPath("$.processed").value(true));
    assertEquals(TicketStatus.PAID, orders.findById(order.getId()).orElseThrow().getStatus());
  }

  @Test
  void organizerSalesReportAndExportLoadScopedPaidOrders() throws Exception {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    User organizer = new User();
    organizer.setUsername("rptorg_" + suffix);
    organizer.setEmail("report.organizer." + suffix + "@campus.test");
    organizer.setPassword(passwordEncoder.encode("TestPassword1!"));
    organizer.setRole(Role.EVENT_ORGANIZER);
    organizer.setEmailVerified(true);
    organizer = users.saveAndFlush(organizer);

    User attendee = new User();
    attendee.setUsername("rptatt_" + suffix);
    attendee.setEmail("report.attendee." + suffix + "@campus.test");
    attendee.setPassword(passwordEncoder.encode("TestPassword1!"));
    attendee.setRole(Role.ATTENDEE);
    attendee.setEmailVerified(true);
    attendee = users.saveAndFlush(attendee);

    CampusEvent event = new CampusEvent();
    event.setTitle("Sales report event " + suffix);
    event.setDescription("Sales report endpoint test");
    event.setVenue("Main Hall");
    event.setStatus(EventStatus.PUBLISHED);
    event.setOrganizer(organizer);
    event = events.saveAndFlush(event);

    TicketTier tier = new TicketTier();
    tier.setEvent(event);
    tier.setName("General Admission");
    tier.setPriceInCentavos(15000);
    tier.setCapacity(50);
    tier.setSoldCount(2);
    tier = tiers.saveAndFlush(tier);

    TicketOrder order = new TicketOrder();
    order.setAttendee(attendee);
    order.setTier(tier);
    order.setQuantity(2);
    order.setUnitPriceInCentavos(1250);
    order.setStatus(TicketStatus.PAID);
    order.setPaymentReference("report-payment-" + suffix);
    order.setPaidAt(Instant.now());
    orders.saveAndFlush(order);

    MvcResult login = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of(
          "email", organizer.getEmail(),
          "password", "TestPassword1!"
        ))))
      .andExpect(status().isOk())
      .andReturn();
    Cookie session = new Cookie(
      "campus_session",
      objectMapper.readTree(login.getResponse().getContentAsString()).path("accessToken").asText()
    );

    mockMvc.perform(get("/api/campus-events/reports/sales/details").cookie(session))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$[0].revenueInCentavos").value(2500))
      .andExpect(jsonPath("$[0].paidTickets").value(2));

    mockMvc.perform(get("/api/campus-events/reports/sales/orders").cookie(session))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.items[0].totalInCentavos").value(2500))
      .andExpect(jsonPath("$.totalItems").value(1));

    MvcResult csv = mockMvc.perform(get("/api/campus-events/reports/sales/export").cookie(session))
      .andExpect(status().isOk())
      .andReturn();
    org.junit.jupiter.api.Assertions.assertTrue(
      csv.getResponse().getContentAsString().contains("report-payment-" + suffix)
    );
  }

  @Test
  void soldOutReservationReturnsAnActionableConflict() throws Exception {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    User attendee = new User();
    attendee.setUsername("rsv_" + suffix);
    attendee.setEmail("reservation." + suffix + "@campus.test");
    attendee.setPassword(passwordEncoder.encode("TestPassword1!"));
    attendee.setRole(Role.ATTENDEE);
    attendee.setEmailVerified(true);
    attendee = users.saveAndFlush(attendee);

    CampusEvent event = new CampusEvent();
    event.setTitle("Sold out event " + suffix);
    event.setDescription("Reservation conflict test");
    event.setVenue("Main Hall");
    event.setStatus(EventStatus.PUBLISHED);
    event.setOrganizer(attendee);
    event = events.saveAndFlush(event);

    TicketTier tier = new TicketTier();
    tier.setEvent(event);
    tier.setName("General Admission");
    tier.setPriceInCentavos(10000);
    tier.setCapacity(1);
    tier.setSoldCount(1);
    tier = tiers.saveAndFlush(tier);

    MvcResult login = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of(
          "email", attendee.getEmail(),
          "password", "TestPassword1!"
        ))))
      .andExpect(status().isOk())
      .andReturn();
    Cookie session = new Cookie(
      "campus_session",
      objectMapper.readTree(login.getResponse().getContentAsString()).path("accessToken").asText()
    );

    mockMvc.perform(post("/api/ticket-orders")
        .cookie(session)
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of(
          "tierId", tier.getId(),
          "quantity", 1
        ))))
      .andExpect(status().isConflict())
      .andExpect(jsonPath("$.message").value(
        "This ticket tier just sold out. Refresh the event and choose another tier."
      ));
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
    order.setUnitPriceInCentavos(tier.getPriceInCentavos());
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
    String sessionId = "legacy-session-" + UUID.randomUUID();
    var session = sessions.findByReferenceIdAndUser_Id(referenceId, attendee.getId()).orElseThrow();
    session.setProviderType(PaymentProviderType.PAYMENT_SESSION);
    session.setExternalSessionId(sessionId);
    sessions.saveAndFlush(session);
    xendit.enqueueSessions(new XenditClient.SessionResponse(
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
  void verifiedExpiredInvoiceCancelsOrdersAndReleasesCapacityOnce() throws Exception {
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
    order.setUnitPriceInCentavos(tier.getPriceInCentavos());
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
    String invoiceId = xendit.lastInvoiceId();
    XenditClient.InvoiceResponse expired = new XenditClient.InvoiceResponse(
      invoiceId, "https://checkout.test/invoice", referenceId,
      new BigDecimal("100.00"), "PHP", "EXPIRED", null, Instant.now()
    );
    xendit.enqueueInvoices(expired, expired);
    String webhook = objectMapper.writeValueAsString(Map.of(
      "id", invoiceId,
      "external_id", referenceId,
      "status", "EXPIRED",
      "amount", new BigDecimal("100.00"),
      "currency", "PHP"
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
    private XenditClient.InvoiceResponse[] invoiceResponses = new XenditClient.InvoiceResponse[0];
    private int nextSessionResponse;
    private int nextInvoiceResponse;
    private int createdSessions;
    private int createdInvoices;
    private String lastInvoiceId;
    private CreateInvoiceRequest lastInvoiceRequest;

    StubXenditClient(org.springframework.web.client.RestClient.Builder builder) {
      super(builder, "https://api.xendit.co", "");
    }

    @Override
    public InvoiceResponse createInvoice(CreateInvoiceRequest request) {
      lastInvoiceRequest = request;
      lastInvoiceId = "invoice_test_" + ++createdInvoices;
      return new InvoiceResponse(
        lastInvoiceId,
        "https://checkout.test/invoice",
        request.externalId(),
        request.amount(),
        request.currency(),
        "PENDING",
        null,
        Instant.now().plusSeconds(request.invoiceDuration())
      );
    }

    @Override
    public InvoiceResponse getInvoice(String invoiceId) {
      return invoiceResponses[nextInvoiceResponse++];
    }

    @Override
    public SessionResponse getSession(String sessionId) {
      return sessionResponses[nextSessionResponse++];
    }

    void enqueueInvoices(InvoiceResponse... responses) {
      invoiceResponses = responses;
      nextInvoiceResponse = 0;
    }

    void enqueueSessions(SessionResponse... responses) {
      sessionResponses = responses;
      nextSessionResponse = 0;
    }

    String lastInvoiceId() {
      return lastInvoiceId;
    }
  }
}
