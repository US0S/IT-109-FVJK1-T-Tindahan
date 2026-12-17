package com.campus.events.service;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class XenditClient {
  private static final Logger logger = LoggerFactory.getLogger(XenditClient.class);
  private final RestClient restClient;
  private final String secretKey;

  public XenditClient(
    RestClient.Builder builder,
    @Value("${xendit.api-url:https://api.xendit.co}") String apiUrl,
    @Value("${xendit.secret-key:}") String secretKey
  ) {
    this.restClient = builder.baseUrl(apiUrl).build();
    this.secretKey = secretKey;
  }

  public SessionResponse createSession(CreateSessionRequest request) {
    requireConfigured();
    try {
      SessionResponse response = restClient.post()
        .uri("/sessions")
        .header("Idempotency-Key", request.referenceId())
        .headers(headers -> headers.setBasicAuth(secretKey, ""))
        .contentType(MediaType.APPLICATION_JSON)
        .body(request)
        .retrieve()
        .body(SessionResponse.class);
      if (response == null || response.paymentSessionId() == null || response.paymentLinkUrl() == null) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit returned an incomplete checkout session");
      }
      return response;
    } catch (RestClientResponseException exception) {
      logger.warn("Xendit session creation failed with HTTP status {}", exception.getStatusCode());
      throw new ResponseStatusException(
        HttpStatus.BAD_GATEWAY,
        "Xendit could not create a checkout session (provider HTTP "
          + exception.getStatusCode().value()
          + ")"
      );
    } catch (RestClientException exception) {
      logger.warn("Xendit session creation failed: {}", exception.getClass().getSimpleName());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit checkout is temporarily unavailable");
    }
  }

  public SessionResponse getSession(String sessionId) {
    requireConfigured();
    try {
      SessionResponse response = restClient.get()
        .uri("/sessions/{sessionId}", sessionId)
        .headers(headers -> headers.setBasicAuth(secretKey, ""))
        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
        .retrieve()
        .body(SessionResponse.class);
      if (response == null) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit returned an empty session response");
      }
      return response;
    } catch (RestClientResponseException exception) {
      logger.warn("Xendit session lookup failed with HTTP status {}", exception.getStatusCode());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit payment status is temporarily unavailable");
    } catch (RestClientException exception) {
      logger.warn("Xendit session lookup failed: {}", exception.getClass().getSimpleName());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit payment status is temporarily unavailable");
    }
  }

  public InvoiceResponse createInvoice(CreateInvoiceRequest request) {
    requireConfigured();
    try {
      InvoiceResponse response = restClient.post()
        .uri("/v2/invoices")
        .header("Idempotency-Key", request.externalId())
        .headers(headers -> headers.setBasicAuth(secretKey, ""))
        .contentType(MediaType.APPLICATION_JSON)
        .body(request)
        .retrieve()
        .body(InvoiceResponse.class);
      if (response == null || response.id() == null || response.invoiceUrl() == null) {
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit returned an incomplete invoice");
      }
      return response;
    } catch (RestClientResponseException exception) {
      logger.warn("Xendit invoice creation failed with HTTP status {}", exception.getStatusCode());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit could not create an invoice");
    } catch (RestClientException exception) {
      logger.warn("Xendit invoice creation failed: {}", exception.getClass().getSimpleName());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit checkout is temporarily unavailable");
    }
  }

  public InvoiceResponse getInvoice(String invoiceId) {
    requireConfigured();
    try {
      InvoiceResponse response = restClient.get()
        .uri("/v2/invoices/{invoiceId}", invoiceId)
        .headers(headers -> headers.setBasicAuth(secretKey, ""))
        .retrieve()
        .body(InvoiceResponse.class);
      if (response == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit returned an empty invoice");
      return response;
    } catch (RestClientResponseException exception) {
      logger.warn("Xendit invoice lookup failed with HTTP status {}", exception.getStatusCode());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit invoice lookup failed");
    } catch (RestClientException exception) {
      logger.warn("Xendit invoice lookup failed: {}", exception.getClass().getSimpleName());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Xendit payment status is temporarily unavailable");
    }
  }

  private void requireConfigured() {
    if (secretKey.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Xendit sandbox is not configured");
    }
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record CreateSessionRequest(
    @JsonProperty("reference_id") String referenceId,
    @JsonProperty("session_type") String sessionType,
    String mode,
    String currency,
    BigDecimal amount,
    String country,
    Customer customer,
    List<Item> items,
    @JsonProperty("success_return_url") String successReturnUrl,
    @JsonProperty("cancel_return_url") String cancelReturnUrl
  ) {}

  public record Customer(
    @JsonProperty("reference_id") String referenceId,
    String type,
    String email,
    @JsonProperty("individual_detail") IndividualDetail individualDetail
  ) {}

  public record IndividualDetail(
    @JsonProperty("given_names") String givenNames,
    String surname
  ) {}

  public record Item(
    @JsonProperty("reference_id") String referenceId,
    String name,
    String type,
    String category,
    @JsonProperty("net_unit_amount") BigDecimal netUnitAmount,
    long quantity,
    String currency
  ) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record CreateInvoiceRequest(
    @JsonProperty("external_id") String externalId,
    BigDecimal amount,
    String currency,
    @JsonProperty("payer_email") String payerEmail,
    String description,
    @JsonProperty("invoice_duration") long invoiceDuration,
    @JsonProperty("success_redirect_url") String successRedirectUrl,
    @JsonProperty("failure_redirect_url") String failureRedirectUrl
  ) {}

  public record InvoiceResponse(
    String id,
    @JsonProperty("invoice_url") String invoiceUrl,
    @JsonProperty("external_id") String externalId,
    BigDecimal amount,
    String currency,
    String status,
    @JsonProperty("payment_id") String paymentId,
    @JsonProperty("expiry_date") java.time.Instant expiryDate
  ) {}

  public record SessionResponse(
    @JsonProperty("payment_session_id") String paymentSessionId,
    @JsonProperty("payment_link_url") String paymentLinkUrl,
    @JsonProperty("reference_id") String referenceId,
    BigDecimal amount,
    String currency,
    @JsonAlias("payment_session_status") String status,
    @JsonProperty("payment_id") @JsonAlias("payment_request_id") String paymentId,
    @JsonProperty("expires_at") java.time.Instant expiresAt
  ) {}
}
