package com.campus.events.service;

import com.campus.events.dto.PaymentDtos.PaymentResponse;
import com.campus.events.model.PaymentProviderType;
import com.campus.events.model.PaymentSession;
import com.campus.events.model.PaymentSessionStatus;
import com.campus.events.model.PaymentWebhookEvent;
import com.campus.events.model.Role;
import com.campus.events.model.TicketOrder;
import com.campus.events.model.TicketStatus;
import com.campus.events.model.User;
import com.campus.events.repository.PaymentSessionRepository;
import com.campus.events.repository.PaymentWebhookEventRepository;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.repository.TicketTierRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PaymentService {
  private static final Logger logger = LoggerFactory.getLogger(PaymentService.class);
  private final PaymentSessionRepository sessions;
  private final PaymentWebhookEventRepository webhookEvents;
  private final TicketOrderRepository orders;
  private final TicketTierRepository tiers;
  private final XenditClient xendit;
  private final TransactionTemplate transactions;
  private final String callbackToken;
  private final String frontendUrl;
  private final String invoiceDescription;
  private final TicketEmailService ticketEmails;

  @Autowired
  public PaymentService(
    PaymentSessionRepository sessions,
    PaymentWebhookEventRepository webhookEvents,
    TicketOrderRepository orders,
    TicketTierRepository tiers,
    XenditClient xendit,
    PlatformTransactionManager transactionManager,
    @Value("${xendit.callback-token:}") String callbackToken,
    @Value("${app.frontend-url:http://127.0.0.1:3000}") String frontendUrl,
    @Value("${xendit.invoice.description:Campus event ticket purchase}") String invoiceDescription,
    TicketEmailService ticketEmails
  ) {
    this.sessions = sessions;
    this.webhookEvents = webhookEvents;
    this.orders = orders;
    this.tiers = tiers;
    this.xendit = xendit;
    this.transactions = new TransactionTemplate(transactionManager);
    this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.callbackToken = callbackToken;
    this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    this.invoiceDescription = invoiceDescription;
    this.ticketEmails = ticketEmails;
  }

  public PaymentService(
    PaymentSessionRepository sessions,
    PaymentWebhookEventRepository webhookEvents,
    TicketOrderRepository orders,
    TicketTierRepository tiers,
    XenditClient xendit,
    PlatformTransactionManager transactionManager,
    String callbackToken,
    String frontendUrl
  ) {
    this(sessions, webhookEvents, orders, tiers, xendit, transactionManager,
      callbackToken, frontendUrl, "Campus event ticket purchase", null);
  }

  public boolean canReturnToFrontend() {
    return isSafeReturnUrl(frontendUrl);
  }

  public PaymentResponse checkout(Collection<UUID> requestedIds, User actor) {
    if (!isSafeReturnUrl(frontendUrl)) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
        "A public HTTPS or localhost frontend return URL is required");
    }
    requireAttendee(actor);
    if (!actor.isEmailVerified()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verify your email before checking out");
    }
    if (requestedIds == null || requestedIds.isEmpty() || requestedIds.size() > 25) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose between 1 and 25 ticket orders");
    }
    Set<UUID> orderIds = new HashSet<>(requestedIds);
    if (orderIds.size() != requestedIds.size()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate ticket orders were provided");
    }

    PreparedCheckout prepared = transactions.execute(status -> prepareCheckout(orderIds, actor));
    if (prepared == null) {
      throw new IllegalStateException("Unable to prepare checkout");
    }
    if (prepared.existingCheckoutUrl() != null) {
      return prepared.response();
    }

    XenditClient.InvoiceResponse remote;
    try {
      remote = xendit.createInvoice(toXenditInvoiceRequest(prepared));
      validateRemote(prepared, toSessionResponse(remote), false);
    } catch (ResponseStatusException exception) {
      failSession(prepared.sessionId());
      throw exception;
    }

    PaymentResponse response = transactions.execute(status -> attachRemoteInvoice(prepared, remote));
    if (response == null) {
      throw new IllegalStateException("Unable to save Xendit checkout session");
    }
    return response;
  }

  private boolean isSafeReturnUrl(String value) {
    if (value == null || value.isBlank()) return false;
    try {
      java.net.URI uri = java.net.URI.create(value);
      if (uri.getRawUserInfo() != null || uri.getHost() == null
        || uri.getRawQuery() != null || uri.getRawFragment() != null
        || (uri.getRawPath() != null && !uri.getRawPath().isEmpty() && !"/".equals(uri.getRawPath()))) {
        return false;
      }
      if ("https".equalsIgnoreCase(uri.getScheme())) return true;
      return "http".equalsIgnoreCase(uri.getScheme())
        && ("localhost".equalsIgnoreCase(uri.getHost())
          || "127.0.0.1".equals(uri.getHost())
          || "::1".equals(uri.getHost())
          || "[::1]".equals(uri.getHost()));
    } catch (IllegalArgumentException exception) {
      return false;
    }
  }

  public PaymentResponse get(String referenceId, User actor) {
    requireAttendee(actor);
    PaymentSession session = sessions.findByReferenceIdAndUser_Id(referenceId, actor.getId())
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment session not found"));
    return toResponse(session);
  }

  public PaymentResponse sync(String referenceId, User actor) {
    PaymentResponse current = get(referenceId, actor);
    if (current.status() != PaymentSessionStatus.PENDING) return current;
    PaymentSession session = sessions.findByReferenceIdAndUser_Id(referenceId, actor.getId())
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment session not found"));
    if (session.getExternalSessionId() == null) return current;
    XenditClient.SessionResponse remote = getRemoteSession(session);
    PreparedCheckout expected = new PreparedCheckout(
      session.getId(),
      session.getReferenceId(),
      session.getAmountInCentavos(),
      null,
      null,
      null
    );
    RemoteAmountValidation validation = validateRemote(
      expected,
      remote,
      session.getProviderType() == PaymentProviderType.PAYMENT_SESSION
    );
    if (validation == RemoteAmountValidation.LEGACY_OVERCHARGE
      && "COMPLETED".equalsIgnoreCase(remote.status())) {
      applyLegacyOverpayment(session.getId(), remote, null);
    } else {
      applyRemoteStatus(session.getId(), remote, null);
    }
    return get(referenceId, actor);
  }

  public boolean processWebhook(
    String providedCallbackToken,
    String eventType,
    String eventId,
    String externalSessionId
  ) {
    verifyCallbackToken(providedCallbackToken);
    boolean invoiceEvent = "invoice.paid".equals(eventType) || "invoice.expired".equals(eventType);
    boolean paymentSessionEvent = "payment_session.completed".equals(eventType)
      || "payment_session.expired".equals(eventType);
    if (!invoiceEvent && !paymentSessionEvent) {
      return false;
    }
    if (externalSessionId == null || externalSessionId.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Webhook is missing the Xendit checkout ID");
    }
    PaymentSession session = sessions.findByExternalSessionId(externalSessionId)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Xendit checkout not found"));
    boolean invoiceSession = session.getProviderType() == PaymentProviderType.INVOICE;
    if (invoiceSession != invoiceEvent) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Xendit webhook does not match the checkout provider");
    }
    XenditClient.SessionResponse remote = getRemoteSession(session);
    PreparedCheckout expected = new PreparedCheckout(
      session.getId(),
      session.getReferenceId(),
      session.getAmountInCentavos(),
      null,
      null,
      null
    );
    RemoteAmountValidation validation = validateRemote(
      expected,
      remote,
      session.getProviderType() == PaymentProviderType.PAYMENT_SESSION
    );
    String key = eventId == null || eventId.isBlank()
      ? eventType + ":" + externalSessionId
      : eventId;
    if (!"COMPLETED".equalsIgnoreCase(remote.status())
      && !"EXPIRED".equalsIgnoreCase(remote.status())) {
      return false;
    }
    if (validation == RemoteAmountValidation.LEGACY_OVERCHARGE
      && "COMPLETED".equalsIgnoreCase(remote.status())) {
      applyLegacyOverpayment(session.getId(), remote, key);
    } else {
      applyRemoteStatus(session.getId(), remote, key);
    }
    return true;
  }

  private PreparedCheckout prepareCheckout(Set<UUID> orderIds, User actor) {
    List<TicketOrder> selected = orders.findForCheckoutByIdInForUpdate(orderIds);
    if (selected.size() != orderIds.size()
      || selected.stream().anyMatch(order -> !order.getAttendee().getId().equals(actor.getId()))) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "One or more ticket orders were not found");
    }
    if (selected.stream().anyMatch(order -> order.getStatus() != TicketStatus.UNPAID)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Only unpaid ticket orders can be checked out");
    }
    if (actor.getEmail() == null || actor.getEmail().isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A verified email address is required for checkout");
    }

    PaymentSession existing = selected.stream()
      .map(TicketOrder::getPaymentSession)
      .filter(session -> session != null)
      .findFirst()
      .orElse(null);
    if (existing != null) {
      if (selected.stream().anyMatch(order -> order.getPaymentSession() != null
        && !order.getPaymentSession().getId().equals(existing.getId()))) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket orders belong to different payment sessions");
      }
      if (existing.getStatus() == PaymentSessionStatus.PENDING
        && existing.getExternalSessionId() != null
        && existing.getCheckoutUrl() != null) {
        List<TicketOrder> attachedOrders = orders.findByPaymentSession_Id(existing.getId());
        if (attachedOrders.size() != selected.size()
          || !attachedOrders.stream().map(TicketOrder::getId).collect(java.util.stream.Collectors.toSet()).equals(orderIds)) {
          throw new ResponseStatusException(
            HttpStatus.CONFLICT,
            "Some selected orders are already in a different pending checkout. Resume that payment or deselect those orders."
          );
        }
        return new PreparedCheckout(
          existing.getId(),
          existing.getReferenceId(),
          existing.getAmountInCentavos(),
          existing.getCheckoutUrl(),
          null,
          toResponse(existing)
        );
      }
      if (existing.getStatus() == PaymentSessionStatus.PENDING) {
        return preparedFromOrders(existing, selected);
      }
      selected.forEach(order -> order.setPaymentSession(null));
    }

    long amount = selected.stream()
      .map(this::orderAmount)
      .reduce(0L, Math::addExact);
    if (amount <= 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Checkout total must be greater than zero");
    }
    PaymentSession session = new PaymentSession();
    session.setReferenceId(UUID.randomUUID().toString());
    session.setProviderType(PaymentProviderType.INVOICE);
    session.setAmountInCentavos(amount);
    session.setStatus(PaymentSessionStatus.PENDING);
    session.setUser(actor);
    sessions.saveAndFlush(session);
    selected.forEach(order -> order.setPaymentSession(session));
    orders.saveAll(selected);
    return preparedFromOrders(session, selected);
  }

  private PreparedCheckout preparedFromOrders(
    PaymentSession session,
    List<TicketOrder> selected
  ) {
    return new PreparedCheckout(
      session.getId(),
      session.getReferenceId(),
      session.getAmountInCentavos(),
      null,
      selected.get(0).getAttendee().getEmail(),
      null
    );
  }

  private XenditClient.CreateInvoiceRequest toXenditInvoiceRequest(PreparedCheckout prepared) {
    String successUrl = frontendUrl + "/payment/processing?referenceId=" + prepared.referenceId();
    String cancelUrl = frontendUrl + "/checkout?payment=cancelled&referenceId=" + prepared.referenceId();
    return new XenditClient.CreateInvoiceRequest(
      prepared.referenceId(),
      BigDecimal.valueOf(prepared.amountInCentavos(), 2),
      "PHP",
      prepared.payerEmail(),
      invoiceDescription,
      86_400,
      successUrl,
      cancelUrl
    );
  }

  private PaymentResponse attachRemoteInvoice(
    PreparedCheckout prepared,
    XenditClient.InvoiceResponse remote
  ) {
    PaymentSession session = sessions.findByIdForUpdate(prepared.sessionId())
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment session not found"));
    if (session.getStatus() != PaymentSessionStatus.PENDING) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment session is no longer pending");
    }
    session.setProviderType(PaymentProviderType.INVOICE);
    session.setExternalSessionId(remote.id());
    session.setCheckoutUrl(remote.invoiceUrl());
    session.setExpiresAt(remote.expiryDate());
    session.setUpdatedAt(Instant.now());
    return toResponse(sessions.save(session));
  }

  private XenditClient.SessionResponse getRemoteSession(PaymentSession session) {
    if (session.getProviderType() == PaymentProviderType.INVOICE) {
      return toSessionResponse(xendit.getInvoice(session.getExternalSessionId()));
    }
    return xendit.getSession(session.getExternalSessionId());
  }

  private XenditClient.SessionResponse toSessionResponse(XenditClient.InvoiceResponse invoice) {
    String status = invoice.status() == null
      ? "UNKNOWN"
      : switch (invoice.status().toUpperCase(java.util.Locale.ROOT)) {
        case "PAID", "SETTLED" -> "COMPLETED";
        case "EXPIRED", "VOIDED", "FAILED" -> "EXPIRED";
        case "PENDING" -> "ACTIVE";
        default -> "UNKNOWN";
      };
    return new XenditClient.SessionResponse(
      invoice.id(),
      invoice.invoiceUrl(),
      invoice.externalId(),
      invoice.amount(),
      invoice.currency(),
      status,
      invoice.paymentId(),
      invoice.expiryDate()
    );
  }

  private void failSession(UUID sessionId) {
    transactions.executeWithoutResult(status -> sessions.findByIdForUpdate(sessionId).ifPresent(session -> {
      if (session.getExternalSessionId() == null && session.getStatus() == PaymentSessionStatus.PENDING) {
        session.setStatus(PaymentSessionStatus.FAILED);
        session.setUpdatedAt(Instant.now());
        sessions.save(session);
        orders.findByPaymentSession_Id(sessionId).forEach(order -> order.setPaymentSession(null));
      }
    }));
  }

  private RemoteAmountValidation validateRemote(
    PreparedCheckout expected,
    XenditClient.SessionResponse remote,
    boolean allowLegacyAmount
  ) {
    if (!expected.referenceId().equals(remote.referenceId())
      || remote.amount() == null
      || !"PHP".equals(remote.currency())
      || remote.paymentSessionId() == null) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit payment session did not match the order");
    }
    if (remote.amount().compareTo(BigDecimal.valueOf(expected.amountInCentavos(), 2)) == 0) {
      return RemoteAmountValidation.MATCH;
    }
    if (allowLegacyAmount
      && remote.amount().compareTo(BigDecimal.valueOf(expected.amountInCentavos())) == 0) {
      return RemoteAmountValidation.LEGACY_OVERCHARGE;
    }
    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit payment session did not match the order");
  }

  private void applyLegacyOverpayment(
    UUID sessionId,
    XenditClient.SessionResponse remote,
    String eventKey
  ) {
    transactions.executeWithoutResult(status -> {
      PaymentSession session = sessions.findByIdForUpdate(sessionId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment session not found"));
      if (eventKey != null && webhookEvents.existsByEventKey(eventKey)) return;
      if (session.getStatus() == PaymentSessionStatus.PENDING) {
        List<TicketOrder> attachedOrders = orders.findByPaymentSession_Id(session.getId());
        if (attachedOrders.isEmpty()
          || attachedOrders.stream().anyMatch(order -> order.getStatus() != TicketStatus.UNPAID)) {
          throw new ResponseStatusException(HttpStatus.CONFLICT, "No unpaid ticket orders are attached to this payment");
        }
        Instant paidAt = Instant.now();
        session.setStatus(PaymentSessionStatus.REFUND_REQUIRED);
        session.setPaidAt(paidAt);
        session.setExternalPaymentId(remote.paymentId());
        attachedOrders.forEach(order -> {
          order.setStatus(TicketStatus.PAID);
          order.setPaymentReference(remote.paymentId() == null
            ? session.getExternalSessionId()
            : remote.paymentId());
          order.setPaidAt(paidAt);
        });
        attachedOrders.forEach(ticketEmails::sendPaidTicketAsync);
        logger.error(
          "Legacy Xendit session used centavos as PHP; refund review is required for reference {}",
          session.getReferenceId()
        );
      }
      session.setUpdatedAt(Instant.now());
      sessions.save(session);
      if (eventKey != null) {
        PaymentWebhookEvent received = new PaymentWebhookEvent();
        received.setEventKey(eventKey);
        webhookEvents.save(received);
      }
    });
  }

  private void applyRemoteStatus(UUID sessionId, XenditClient.SessionResponse remote, String eventKey) {
    transactions.executeWithoutResult(status -> {
      PaymentSession session = sessions.findByIdForUpdate(sessionId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment session not found"));
      if (eventKey != null && webhookEvents.existsByEventKey(eventKey)) return;
      boolean completed = "COMPLETED".equalsIgnoreCase(remote.status());
      boolean expired = "EXPIRED".equalsIgnoreCase(remote.status());
      if (!completed && !expired) return;
      if (completed) {
        if (session.getStatus() == PaymentSessionStatus.PENDING) {
          List<TicketOrder> attachedOrders = orders.findByPaymentSession_Id(session.getId());
          if (attachedOrders.isEmpty()
            || attachedOrders.stream().anyMatch(order -> order.getStatus() != TicketStatus.UNPAID)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No unpaid ticket orders are attached to this payment");
          }
          Instant paidAt = Instant.now();
          session.setStatus(PaymentSessionStatus.PAID);
          session.setPaidAt(paidAt);
          session.setExternalPaymentId(remote.paymentId());
          attachedOrders.forEach(order -> {
            order.setStatus(TicketStatus.PAID);
            order.setPaymentReference(remote.paymentId() == null
              ? session.getExternalSessionId()
              : remote.paymentId());
            order.setPaidAt(paidAt);
          });
        } else if (session.getStatus() == PaymentSessionStatus.EXPIRED) {
          session.setStatus(PaymentSessionStatus.REFUND_REQUIRED);
          session.setPaidAt(Instant.now());
          session.setExternalPaymentId(remote.paymentId());
          logger.warn("Late Xendit payment requires manual refund review for reference {}", session.getReferenceId());
        }
      } else if (expired && session.getStatus() == PaymentSessionStatus.PENDING) {
        session.setStatus(PaymentSessionStatus.EXPIRED);
        for (TicketOrder order : orders.findByPaymentSession_Id(session.getId())) {
          if (order.getStatus() != TicketStatus.UNPAID) continue;
          var tier = tiers.findByIdForUpdate(order.getTier().getId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Ticket tier not found while releasing capacity"));
          if (tier.getSoldCount() < order.getQuantity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ticket capacity reservation is inconsistent");
          }
          tier.setSoldCount(tier.getSoldCount() - order.getQuantity());
          tiers.save(tier);
          order.setStatus(TicketStatus.CANCELLED);
        }
      }
      session.setUpdatedAt(Instant.now());
      sessions.save(session);
      if (eventKey != null) {
        PaymentWebhookEvent received = new PaymentWebhookEvent();
        received.setEventKey(eventKey);
        webhookEvents.save(received);
      }
    });
  }

  private long orderAmount(TicketOrder order) {
    return Math.multiplyExact((long) order.getUnitPriceInCentavos(), order.getQuantity());
  }

  private PaymentResponse toResponse(PaymentSession session) {
    return new PaymentResponse(
      session.getReferenceId(),
      session.getStatus(),
      session.getAmountInCentavos(),
      session.getCheckoutUrl(),
      session.getExpiresAt()
    );
  }

  private void verifyCallbackToken(String provided) {
    if (callbackToken.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Xendit webhook verification is not configured");
    }
    if (provided == null || !MessageDigest.isEqual(
      callbackToken.getBytes(StandardCharsets.UTF_8),
      provided.getBytes(StandardCharsets.UTF_8)
    )) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Xendit callback token");
    }
  }

  private void requireAttendee(User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    if (actor.getRole() != Role.ATTENDEE) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only attendees can check out tickets");
    }
  }

  private record PreparedCheckout(
    UUID sessionId,
    String referenceId,
    long amountInCentavos,
    String existingCheckoutUrl,
    String payerEmail,
    PaymentResponse cachedResponse
  ) {
    private PaymentResponse response() {
      return cachedResponse;
    }
  }

  private enum RemoteAmountValidation {
    MATCH,
    LEGACY_OVERCHARGE
  }
}
