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
@Table(name = "password_reset_requests")
public class PasswordResetRequest {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false, length = 150)
  private String email;

  @Column(columnDefinition = "text")
  private String reason;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PasswordResetRequestStatus status = PasswordResetRequestStatus.PENDING;

  @Column(unique = true, length = 64)
  private String tokenHash;

  private Instant tokenExpiresAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "reviewed_by")
  private User reviewedBy;

  @Column(columnDefinition = "text")
  private String reviewNotes;

  @Column(nullable = false, updatable = false)
  private Instant createdAt = Instant.now();

  private Instant reviewedAt;
  private Instant completedAt;

  public UUID getId() { return id; }
  public User getUser() { return user; }
  public void setUser(User user) { this.user = user; }
  public String getEmail() { return email; }
  public void setEmail(String email) { this.email = email; }
  public String getReason() { return reason; }
  public void setReason(String reason) { this.reason = reason; }
  public PasswordResetRequestStatus getStatus() { return status; }
  public void setStatus(PasswordResetRequestStatus status) { this.status = status; }
  public String getTokenHash() { return tokenHash; }
  public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
  public Instant getTokenExpiresAt() { return tokenExpiresAt; }
  public void setTokenExpiresAt(Instant tokenExpiresAt) { this.tokenExpiresAt = tokenExpiresAt; }
  public User getReviewedBy() { return reviewedBy; }
  public void setReviewedBy(User reviewedBy) { this.reviewedBy = reviewedBy; }
  public String getReviewNotes() { return reviewNotes; }
  public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getReviewedAt() { return reviewedAt; }
  public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
  public Instant getCompletedAt() { return completedAt; }
  public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
