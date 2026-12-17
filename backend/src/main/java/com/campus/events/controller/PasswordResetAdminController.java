package com.campus.events.controller;

import com.campus.events.dto.PasswordResetDtos;
import com.campus.events.dto.PasswordResetDtos.QueueItem;
import com.campus.events.dto.PasswordResetDtos.QueuePage;
import com.campus.events.model.PasswordResetRequestStatus;
import com.campus.events.model.User;
import com.campus.events.service.PasswordResetService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/password-reset-requests")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class PasswordResetAdminController {
  private final PasswordResetService passwordResets;

  public PasswordResetAdminController(PasswordResetService passwordResets) {
    this.passwordResets = passwordResets;
  }

  @GetMapping
  public QueuePage queue(
    @RequestParam(required = false) PasswordResetRequestStatus status,
    @RequestParam(required = false) String q,
    @RequestParam(defaultValue = "0") int page,
    @RequestParam(defaultValue = "15") int size
  ) {
    return passwordResets.queue(status, q, page, size);
  }

  @PatchMapping("/{id}/approve")
  public QueueItem approve(
    @PathVariable UUID id,
    @AuthenticationPrincipal User reviewer,
    @Valid @RequestBody(required = false) PasswordResetDtos.Review review
  ) {
    return passwordResets.approve(id, reviewer, review == null ? new PasswordResetDtos.Review(null) : review);
  }

  @PatchMapping("/{id}/reject")
  public QueueItem reject(
    @PathVariable UUID id,
    @AuthenticationPrincipal User reviewer,
    @Valid @RequestBody(required = false) PasswordResetDtos.Review review
  ) {
    return passwordResets.reject(id, reviewer, review == null ? new PasswordResetDtos.Review(null) : review);
  }
}
