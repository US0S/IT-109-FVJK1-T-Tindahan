package com.campus.events.dto;

import com.campus.events.model.OrganizerApplicationStatus;
import com.campus.events.model.OrganizationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class OrganizerApplicationDtos {
  private OrganizerApplicationDtos() {}

  public record SubmitRequest(
    @NotBlank @Size(max = 150) String organizationName,
    @NotNull OrganizationType organizationType,
    @NotBlank @Size(max = 120) String positionTitle,
    @NotBlank @Size(max = 100) String studentOrEmployeeId,
    @NotBlank @Size(max = 2048) String proofDocumentUrl,
    @NotBlank @Size(max = 4000) String justification,
    @Size(max = 4096) String captchaToken
  ) {}

  public record ReviewRequest(@Size(max = 2000) String reviewNotes) {}

  public record ApplicationResponse(
    UUID id,
    UUID userId,
    String username,
    String email,
    String organizationName,
    OrganizationType organizationType,
    String positionTitle,
    String studentOrEmployeeId,
    String proofDocumentUrl,
    String justification,
    OrganizerApplicationStatus status,
    String reviewNotes,
    String reviewedBy,
    Instant reviewedAt,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
