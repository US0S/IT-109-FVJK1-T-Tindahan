package com.campus.events.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.campus.events.model.User;
import com.campus.events.repository.PaymentSessionRepository;
import com.campus.events.repository.PaymentWebhookEventRepository;
import com.campus.events.repository.TicketOrderRepository;
import com.campus.events.repository.TicketTierRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

class PaymentServiceReturnUrlTest {
  @Test
  void checkoutRejectsNonLocalHttpFrontendBeforeCreatingInvoice() {
    XenditClient xendit = mock(XenditClient.class);
    PaymentSessionRepository sessions = mock(PaymentSessionRepository.class);
    PaymentService service = createService("http://example.test", xendit, sessions);

    ResponseStatusException exception = assertThrows(
      ResponseStatusException.class,
      () -> service.checkout(List.of(UUID.randomUUID()), "Attendee", new User())
    );

    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatusCode());
    assertTrue(exception.getReason().contains("localhost"));
    verify(sessions, never()).saveAndFlush(any());
    verify(xendit, never()).createInvoice(any());
  }

  @Test
  void allowsHttpsAndLocalHttpFrontendReturnUrls() {
    assertTrue(createService("https://events.example.test").canReturnToFrontend());
    assertTrue(createService("http://localhost:3000").canReturnToFrontend());
    org.junit.jupiter.api.Assertions.assertFalse(
      createService("http://127.0.0.1:3000").canReturnToFrontend()
    );
    org.junit.jupiter.api.Assertions.assertFalse(
      createService("http://[::1]:3000").canReturnToFrontend()
    );
    org.junit.jupiter.api.Assertions.assertFalse(
      createService("http://192.168.1.20:3000").canReturnToFrontend()
    );
  }

  private PaymentService createService(String frontendUrl) {
    return createService(frontendUrl, mock(XenditClient.class), mock(PaymentSessionRepository.class));
  }

  private PaymentService createService(
    String frontendUrl,
    XenditClient xendit,
    PaymentSessionRepository sessions
  ) {
    return new PaymentService(
      sessions,
      mock(PaymentWebhookEventRepository.class),
      mock(TicketOrderRepository.class),
      mock(TicketTierRepository.class),
      xendit,
      mock(PlatformTransactionManager.class),
      "callback-token",
      frontendUrl
    );
  }
}
