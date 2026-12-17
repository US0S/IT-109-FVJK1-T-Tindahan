package com.campus.events.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_sessions")
public class PaymentSession {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false, unique = true, length = 36)
  private String referenceId;

  @Column(unique = true)
  private String externalSessionId;

  private String externalPaymentId;
  private String checkoutUrl;

  @Column(nullable = false)
  private long amountInCentavos;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private PaymentSessionStatus status = PaymentSessionStatus.PENDING;

  @Enumerated(EnumType.STRING)
  @Column(name = "provider_type", nullable = false)
  private PaymentProviderType providerType = PaymentProviderType.PAYMENT_SESSION;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  private Instant expiresAt;
  private Instant paidAt;
  @Column(nullable = false)
  private Instant createdAt = Instant.now();
  @Column(nullable = false)
  private Instant updatedAt = Instant.now();

  public UUID getId() { return id; }
  public String getReferenceId() { return referenceId; }
  public void setReferenceId(String referenceId) { this.referenceId = referenceId; }
  public String getExternalSessionId() { return externalSessionId; }
  public void setExternalSessionId(String externalSessionId) { this.externalSessionId = externalSessionId; }
  public String getExternalPaymentId() { return externalPaymentId; }
  public void setExternalPaymentId(String externalPaymentId) { this.externalPaymentId = externalPaymentId; }
  public String getCheckoutUrl() { return checkoutUrl; }
  public void setCheckoutUrl(String checkoutUrl) { this.checkoutUrl = checkoutUrl; }
  public long getAmountInCentavos() { return amountInCentavos; }
  public void setAmountInCentavos(long amountInCentavos) { this.amountInCentavos = amountInCentavos; }
  public PaymentSessionStatus getStatus() { return status; }
  public void setStatus(PaymentSessionStatus status) { this.status = status; }
  public PaymentProviderType getProviderType() { return providerType; }
  public void setProviderType(PaymentProviderType providerType) { this.providerType = providerType; }
  public User getUser() { return user; }
  public void setUser(User user) { this.user = user; }
  public Instant getExpiresAt() { return expiresAt; }
  public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
  public Instant getPaidAt() { return paidAt; }
  public void setPaidAt(Instant paidAt) { this.paidAt = paidAt; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
