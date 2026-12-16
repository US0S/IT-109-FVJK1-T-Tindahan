package com.campus.events.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_webhook_events")
public class PaymentWebhookEvent {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(nullable = false, unique = true, length = 200)
  private String eventKey;

  @Column(nullable = false)
  private Instant receivedAt = Instant.now();

  public UUID getId() { return id; }
  public String getEventKey() { return eventKey; }
  public void setEventKey(String eventKey) { this.eventKey = eventKey; }
  public Instant getReceivedAt() { return receivedAt; }
}
