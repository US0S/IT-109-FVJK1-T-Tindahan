package com.campus.events.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class XenditClientInvoiceTest {
  @Test
  void createsInvoiceWithLegacyApiRedirectAndIdempotencyFields() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    XenditClient client = new XenditClient(builder, "https://api.xendit.co", "secret");
    XenditClient.CreateInvoiceRequest request = new XenditClient.CreateInvoiceRequest(
      "ticket-reference",
      new BigDecimal("125.00"),
      "PHP",
      "attendee@example.test",
      "Campus event ticket purchase",
      86_400,
      "http://localhost:3000/payment/processing?referenceId=ticket-reference",
      "http://localhost:3000/checkout?payment=cancelled&referenceId=ticket-reference"
    );

    server.expect(requestTo("https://api.xendit.co/v2/invoices"))
      .andExpect(method(HttpMethod.POST))
      .andExpect(header("Idempotency-Key", "ticket-reference"))
      .andExpect(header("Authorization", "Basic c2VjcmV0Og=="))
      .andExpect(content().json("""
        {
          "external_id":"ticket-reference",
          "amount":125.00,
          "currency":"PHP",
          "payer_email":"attendee@example.test",
          "description":"Campus event ticket purchase",
          "invoice_duration":86400,
          "success_redirect_url":"http://localhost:3000/payment/processing?referenceId=ticket-reference",
          "failure_redirect_url":"http://localhost:3000/checkout?payment=cancelled&referenceId=ticket-reference"
        }
        """))
      .andRespond(withSuccess("""
        {
          "id":"invoice_test_1",
          "invoice_url":"https://checkout.test/invoice",
          "external_id":"ticket-reference",
          "amount":125,
          "currency":"PHP",
          "status":"PENDING",
          "expiry_date":"2026-12-17T12:00:00Z"
        }
        """, MediaType.APPLICATION_JSON));

    XenditClient.InvoiceResponse response = client.createInvoice(request);

    assertEquals("invoice_test_1", response.id());
    assertEquals("https://checkout.test/invoice", response.invoiceUrl());
    assertEquals(Instant.parse("2026-12-17T12:00:00Z"), response.expiryDate());
    server.verify();
  }

  @Test
  void looksUpInvoiceByProviderId() {
    RestClient.Builder builder = RestClient.builder();
    MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    XenditClient client = new XenditClient(builder, "https://api.xendit.co", "secret");

    server.expect(requestTo("https://api.xendit.co/v2/invoices/invoice_test_2"))
      .andExpect(method(HttpMethod.GET))
      .andExpect(header("Authorization", "Basic c2VjcmV0Og=="))
      .andRespond(withSuccess("""
        {
          "id":"invoice_test_2",
          "external_id":"ticket-reference",
          "amount":125,
          "currency":"PHP",
          "status":"PAID",
          "payment_id":"payment_test_2"
        }
        """, MediaType.APPLICATION_JSON));

    XenditClient.InvoiceResponse response = client.getInvoice("invoice_test_2");

    assertEquals("ticket-reference", response.externalId());
    assertEquals("PAID", response.status());
    assertEquals("payment_test_2", response.paymentId());
    server.verify();
  }
}
