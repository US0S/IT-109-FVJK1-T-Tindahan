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
@Table(name = "organizer_applications")
public class OrganizerApplication {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false, length = 150)
  private String organizationName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private OrganizationType organizationType;

  @Column(nullable = false, length = 120)
  private String positionTitle;

  @Column(nullable = false, length = 100)
  private String studentOrEmployeeId;

  @Column(length = 2048)
  private String proofDocumentUrl;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String justification;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private OrganizerApplicationStatus status = OrganizerApplicationStatus.PENDING;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "reviewed_by")
  private User reviewedBy;

  @Column(columnDefinition = "TEXT")
  private String reviewNotes;

  private Instant reviewedAt;
  @Column(nullable = false, updatable = false)
  private Instant createdAt = Instant.now();
  @Column(nullable = false)
  private Instant updatedAt = Instant.now();

  public UUID getId() { return id; }
  public User getUser() { return user; }
  public void setUser(User user) { this.user = user; }
  public String getOrganizationName() { return organizationName; }
  public void setOrganizationName(String organizationName) { this.organizationName = organizationName; }
  public OrganizationType getOrganizationType() { return organizationType; }
  public void setOrganizationType(OrganizationType organizationType) { this.organizationType = organizationType; }
  public String getPositionTitle() { return positionTitle; }
  public void setPositionTitle(String positionTitle) { this.positionTitle = positionTitle; }
  public String getStudentOrEmployeeId() { return studentOrEmployeeId; }
  public void setStudentOrEmployeeId(String studentOrEmployeeId) { this.studentOrEmployeeId = studentOrEmployeeId; }
  public String getProofDocumentUrl() { return proofDocumentUrl; }
  public void setProofDocumentUrl(String proofDocumentUrl) { this.proofDocumentUrl = proofDocumentUrl; }
  public String getJustification() { return justification; }
  public void setJustification(String justification) { this.justification = justification; }
  public OrganizerApplicationStatus getStatus() { return status; }
  public void setStatus(OrganizerApplicationStatus status) { this.status = status; }
  public User getReviewedBy() { return reviewedBy; }
  public void setReviewedBy(User reviewedBy) { this.reviewedBy = reviewedBy; }
  public String getReviewNotes() { return reviewNotes; }
  public void setReviewNotes(String reviewNotes) { this.reviewNotes = reviewNotes; }
  public Instant getReviewedAt() { return reviewedAt; }
  public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
