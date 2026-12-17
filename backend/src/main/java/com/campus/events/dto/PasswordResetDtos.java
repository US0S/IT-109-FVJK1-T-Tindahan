package com.campus.events.dto;

import com.campus.events.model.PasswordResetRequestStatus;
import com.campus.events.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PasswordResetDtos {
  private PasswordResetDtos() {}

  public record Request(
    @NotBlank @Email @Size(max = 150) String email,
    @Size(max = 500) String reason,
    @Size(max = 8192) String captchaToken
  ) {}

  public record ValidateToken(@NotBlank @Size(max = 128) String token) {}

  public record Reset(
    @NotBlank @Size(max = 128) String token,
    @NotBlank @Pattern(
      regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)[A-Za-z\\d@$!%*?&#]{8,64}$",
      message = "Password must be 8–64 characters and include an uppercase letter, lowercase letter, and number"
    ) String newPassword
  ) {}

  public record Review(@Size(max = 500) String notes) {}

  public record RequestResponse(String message) {}
  public record TokenValidation(boolean valid, String message) {}

  public record QueueItem(
    UUID id,
    UUID userId,
    String username,
    String email,
    String fullName,
    Role role,
    String reason,
    PasswordResetRequestStatus status,
    String reviewerUsername,
    String reviewNotes,
    Instant requestedAt,
    Instant reviewedAt,
    Instant tokenExpiresAt,
    Instant completedAt
  ) {}

  public record QueuePage(
    List<QueueItem> items,
    int page,
    int pageSize,
    long totalItems,
    int totalPages,
    long pendingCount,
    boolean hasPrevious,
    boolean hasNext
  ) {}
}
