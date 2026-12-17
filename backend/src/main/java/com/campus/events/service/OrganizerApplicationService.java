package com.campus.events.service;

import com.campus.events.dto.OrganizerApplicationDtos.ApplicationResponse;
import com.campus.events.dto.OrganizerApplicationDtos.ReviewRequest;
import com.campus.events.dto.OrganizerApplicationDtos.SubmitRequest;
import com.campus.events.model.OrganizerApplication;
import com.campus.events.model.OrganizerApplicationStatus;
import com.campus.events.model.Role;
import com.campus.events.model.User;
import com.campus.events.repository.OrganizerApplicationRepository;
import com.campus.events.repository.UserRepository;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrganizerApplicationService {
  private final OrganizerApplicationRepository applications;
  private final UserRepository users;
  private final EmailVerificationService email;
  private final CaptchaService captcha;

  public OrganizerApplicationService(
    OrganizerApplicationRepository applications,
    UserRepository users,
    EmailVerificationService email,
    CaptchaService captcha
  ) {
    this.applications = applications;
    this.users = users;
    this.email = email;
    this.captcha = captcha;
  }

  @Transactional
  public ApplicationResponse submit(SubmitRequest request, User actor) {
    requireRole(actor, Role.ATTENDEE);
    captcha.verify(request.captchaToken());
    User applicant = users.findByIdForUpdate(actor.getId())
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Applicant account not found"));
    if (applicant.getRole() != Role.ATTENDEE) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only attendees can apply");
    }
    if (applications.existsByUser_IdAndStatus(applicant.getId(), OrganizerApplicationStatus.PENDING)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have an application awaiting review");
    }
    String proofUrl = request.proofDocumentUrl() == null || request.proofDocumentUrl().isBlank()
      ? null
      : request.proofDocumentUrl().trim();
    if (proofUrl != null && !isHttpsUrl(proofUrl)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Proof document link must use HTTPS");
    }

    OrganizerApplication application = new OrganizerApplication();
    application.setUser(applicant);
    application.setOrganizationName(request.organizationName().trim());
    application.setOrganizationType(request.organizationType());
    application.setPositionTitle(request.positionTitle().trim());
    application.setStudentOrEmployeeId(request.studentOrEmployeeId().trim());
    application.setProofDocumentUrl(proofUrl);
    application.setJustification(request.justification().trim());
    return toResponse(applications.save(application));
  }

  @Transactional(readOnly = true)
  public List<ApplicationResponse> mine(User actor) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    return applications.findByUser_IdOrderByCreatedAtDesc(actor.getId()).stream()
      .map(this::toResponse)
      .toList();
  }

  @Transactional(readOnly = true)
  public List<ApplicationResponse> pending(User actor) {
    requireRole(actor, Role.SUPER_ADMIN);
    return applications.findByStatusOrderByCreatedAtAsc(OrganizerApplicationStatus.PENDING).stream()
      .map(this::toResponse)
      .toList();
  }

  @Transactional(readOnly = true)
  public List<ApplicationResponse> reviewQueue(OrganizerApplicationStatus status, User actor) {
    requireRole(actor, Role.SUPER_ADMIN);
    List<OrganizerApplication> results = status == null
      ? applications.findAllByOrderByCreatedAtDesc()
      : applications.findByStatusOrderByCreatedAtAsc(status);
    return results.stream().map(this::toResponse).toList();
  }

  @Transactional
  public ApplicationResponse review(
    UUID id,
    boolean approve,
    ReviewRequest request,
    User reviewer
  ) {
    requireRole(reviewer, Role.SUPER_ADMIN);
    OrganizerApplication application = applications.findById(id)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
    if (application.getStatus() != OrganizerApplicationStatus.PENDING) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "This application has already been reviewed");
    }

    Instant now = Instant.now();
    User applicant = application.getUser();
    application.setStatus(approve ? OrganizerApplicationStatus.APPROVED : OrganizerApplicationStatus.REJECTED);
    application.setReviewedBy(reviewer);
    application.setReviewNotes(request.reviewNotes() == null ? null : request.reviewNotes().trim());
    application.setReviewedAt(now);
    application.setUpdatedAt(now);
    if (approve) {
      applicant.setRole(Role.EVENT_ORGANIZER);
      applicant.setTokenVersion(Math.incrementExact(applicant.getTokenVersion()));
      applicant.setUpdatedAt(now);
      users.save(applicant);
    }
    email.sendOrganizerApplicationDecision(applicant, application.getStatus(), application.getReviewNotes());
    return toResponse(applications.save(application));
  }

  private ApplicationResponse toResponse(OrganizerApplication application) {
    User applicant = application.getUser();
    return new ApplicationResponse(
      application.getId(),
      applicant.getId(),
      applicant.getUsername(),
      applicant.getEmail(),
      application.getOrganizationName(),
      application.getOrganizationType(),
      application.getPositionTitle(),
      application.getStudentOrEmployeeId(),
      application.getProofDocumentUrl(),
      application.getJustification(),
      application.getStatus(),
      application.getReviewNotes(),
      application.getReviewedBy() == null ? null : application.getReviewedBy().getUsername(),
      application.getReviewedAt(),
      application.getCreatedAt(),
      application.getUpdatedAt()
    );
  }

  private boolean isHttpsUrl(String value) {
    try {
      URI uri = URI.create(value);
      return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
    } catch (IllegalArgumentException exception) {
      return false;
    }
  }

  private void requireRole(User actor, Role role) {
    if (actor == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    }
    if (actor.getRole() != role) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to access this resource");
    }
  }
}
