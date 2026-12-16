package com.campus.events.controller;

import com.campus.events.dto.OrganizerApplicationDtos.ApplicationResponse;
import com.campus.events.dto.OrganizerApplicationDtos.ReviewRequest;
import com.campus.events.dto.OrganizerApplicationDtos.SubmitRequest;
import com.campus.events.model.User;
import com.campus.events.model.OrganizerApplicationStatus;
import com.campus.events.service.OrganizerApplicationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/organizer-applications")
public class OrganizerApplicationController {
  private final OrganizerApplicationService applications;

  public OrganizerApplicationController(OrganizerApplicationService applications) {
    this.applications = applications;
  }

  @GetMapping("/mine")
  @PreAuthorize("isAuthenticated()")
  public List<ApplicationResponse> mine(@AuthenticationPrincipal User actor) {
    return applications.mine(actor);
  }

  @PostMapping
  @PreAuthorize("hasRole('ATTENDEE')")
  public ApplicationResponse submit(
    @Valid @RequestBody SubmitRequest request,
    @AuthenticationPrincipal User actor
  ) {
    return applications.submit(request, actor);
  }

  @GetMapping("/pending")
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public List<ApplicationResponse> pending(@AuthenticationPrincipal User actor) {
    return applications.pending(actor);
  }

  @GetMapping
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public List<ApplicationResponse> reviewQueue(
    @RequestParam(required = false) OrganizerApplicationStatus status,
    @AuthenticationPrincipal User actor
  ) {
    return applications.reviewQueue(status, actor);
  }

  @PostMapping("/{id}/approve")
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public ApplicationResponse approve(
    @PathVariable UUID id,
    @Valid @RequestBody ReviewRequest request,
    @AuthenticationPrincipal User reviewer
  ) {
    return applications.review(id, true, request, reviewer);
  }

  @PostMapping("/{id}/reject")
  @PreAuthorize("hasRole('SUPER_ADMIN')")
  public ApplicationResponse reject(
    @PathVariable UUID id,
    @Valid @RequestBody ReviewRequest request,
    @AuthenticationPrincipal User reviewer
  ) {
    return applications.review(id, false, request, reviewer);
  }
}
