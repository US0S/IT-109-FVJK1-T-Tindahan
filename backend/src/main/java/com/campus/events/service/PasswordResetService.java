package com.campus.events.service;

import com.campus.events.dto.PasswordResetDtos;
import com.campus.events.dto.PasswordResetDtos.QueueItem;
import com.campus.events.dto.PasswordResetDtos.QueuePage;
import com.campus.events.model.PasswordResetRequest;
import com.campus.events.model.PasswordResetRequestStatus;
import com.campus.events.model.User;
import com.campus.events.repository.PasswordResetRequestRepository;
import com.campus.events.repository.UserRepository;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PasswordResetService {
  private static final Duration RESET_TOKEN_LIFETIME = Duration.ofHours(1);
  private static final int PAGE_SIZE = 15;
  private static final String REQUEST_MESSAGE =
    "If the account is eligible, your request has been submitted for administrator review.";
  private static final List<PasswordResetRequestStatus> OPEN_STATUSES =
    List.of(PasswordResetRequestStatus.PENDING, PasswordResetRequestStatus.APPROVED);

  private final PasswordResetRequestRepository requests;
  private final UserRepository users;
  private final PasswordEncoder passwordEncoder;
  private final CaptchaService captcha;
  private final EmailVerificationService email;
  private final String frontendUrl;
  private final SecureRandom secureRandom = new SecureRandom();

  public PasswordResetService(
    PasswordResetRequestRepository requests,
    UserRepository users,
    PasswordEncoder passwordEncoder,
    CaptchaService captcha,
    EmailVerificationService email,
    @org.springframework.beans.factory.annotation.Value("${app.frontend-url:http://127.0.0.1:3000}")
      String frontendUrl
  ) {
    this.requests = requests;
    this.users = users;
    this.passwordEncoder = passwordEncoder;
    this.captcha = captcha;
    this.email = email;
    this.frontendUrl = frontendUrl;
  }

  @Transactional
  public PasswordResetDtos.RequestResponse request(PasswordResetDtos.Request request) {
    captcha.verify(request.captchaToken());
    requests.expireApprovedRequests(Instant.now());
    String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
    users.findByEmailForUpdate(normalizedEmail)
      .filter(User::isActive)
      .ifPresent(user -> {
        if (requests.findFirstByUser_IdAndStatusInOrderByCreatedAtDesc(
          user.getId(),
          OPEN_STATUSES
        ).isPresent()) return;

        PasswordResetRequest resetRequest = new PasswordResetRequest();
        resetRequest.setUser(user);
        resetRequest.setEmail(normalizedEmail);
        resetRequest.setReason(cleanReason(request.reason()));
        resetRequest.setStatus(PasswordResetRequestStatus.PENDING);
        requests.save(resetRequest);
      });
    return new PasswordResetDtos.RequestResponse(REQUEST_MESSAGE);
  }

  @Transactional
  public PasswordResetDtos.TokenValidation validateToken(String rawToken) {
    PasswordResetRequest resetRequest = approvedRequest(rawToken);
    return new PasswordResetDtos.TokenValidation(true, "This reset link is valid.");
  }

  @Transactional
  public PasswordResetDtos.RequestResponse reset(PasswordResetDtos.Reset request) {
    PasswordResetRequest resetRequest = approvedRequest(request.token());
    Instant now = Instant.now();
    User user = users.findByIdForUpdate(resetRequest.getUser().getId())
      .orElseThrow(() -> invalidToken());
    user.setPassword(passwordEncoder.encode(request.newPassword()));
    user.setHasLocalPassword(true);
    user.setTokenVersion(Math.addExact(user.getTokenVersion(), 1));
    resetRequest.setStatus(PasswordResetRequestStatus.COMPLETED);
    resetRequest.setCompletedAt(now);
    resetRequest.setTokenHash(null);
    resetRequest.setTokenExpiresAt(null);
    return new PasswordResetDtos.RequestResponse("Your password has been updated. Sign in with your new password.");
  }

  @Transactional
  public QueuePage queue(PasswordResetRequestStatus status, String search, int page, int requestedSize) {
    requests.expireApprovedRequests(Instant.now());
    int pageIndex = Math.max(0, page);
    int pageSize = Math.max(1, Math.min(PAGE_SIZE, requestedSize));
    String normalizedSearch = search == null || search.isBlank() ? null : search.trim();
    Specification<PasswordResetRequest> filters = (root, query, builder) -> {
      List<Predicate> predicates = new ArrayList<>();
      if (status != null) predicates.add(builder.equal(root.get("status"), status));
      if (normalizedSearch != null) {
        Join<PasswordResetRequest, User> user = root.join("user");
        String pattern = "%" + normalizedSearch.toLowerCase(Locale.ROOT) + "%";
        predicates.add(builder.or(
          builder.like(builder.lower(root.<String>get("email")), pattern),
          builder.like(builder.lower(user.<String>get("username")), pattern),
          builder.like(builder.lower(builder.coalesce(user.<String>get("fullName"), "")), pattern),
          builder.like(builder.lower(builder.coalesce(root.<String>get("reason"), "")), pattern)
        ));
      }
      return builder.and(predicates.toArray(Predicate[]::new));
    };
    Page<PasswordResetRequest> result = requests.findAll(
      filters,
      PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Direction.DESC, "createdAt"))
    );
    return new QueuePage(
      result.getContent().stream().map(this::toQueueItem).toList(),
      pageIndex,
      pageSize,
      result.getTotalElements(),
      result.getTotalPages(),
      requests.countByStatus(PasswordResetRequestStatus.PENDING),
      result.hasPrevious(),
      result.hasNext()
    );
  }

  @Transactional
  public QueueItem approve(UUID requestId, User reviewer, PasswordResetDtos.Review review) {
    PasswordResetRequest resetRequest = requestForReview(requestId);
    Instant now = Instant.now();
    byte[] tokenBytes = new byte[32];
    secureRandom.nextBytes(tokenBytes);
    String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    resetRequest.setStatus(PasswordResetRequestStatus.APPROVED);
    resetRequest.setTokenHash(TokenHashes.sha256(rawToken));
    resetRequest.setTokenExpiresAt(now.plus(RESET_TOKEN_LIFETIME));
    resetRequest.setReviewedBy(reviewer);
    resetRequest.setReviewedAt(now);
    resetRequest.setReviewNotes(cleanReason(review.notes()));
    String link = frontendUrl.replaceAll("/+$", "") + "/reset-password?token=" + rawToken;
    email.sendPasswordResetLink(resetRequest.getEmail(), link);
    return toQueueItem(resetRequest);
  }

  @Transactional
  public QueueItem reject(UUID requestId, User reviewer, PasswordResetDtos.Review review) {
    PasswordResetRequest resetRequest = requestForReview(requestId);
    resetRequest.setStatus(PasswordResetRequestStatus.REJECTED);
    resetRequest.setReviewedBy(reviewer);
    resetRequest.setReviewedAt(Instant.now());
    resetRequest.setReviewNotes(cleanReason(review.notes()));
    resetRequest.setTokenHash(null);
    resetRequest.setTokenExpiresAt(null);
    return toQueueItem(resetRequest);
  }

  private PasswordResetRequest requestForReview(UUID requestId) {
    PasswordResetRequest resetRequest = requests.findByIdForUpdate(requestId)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Password reset request not found"));
    requests.expireApprovedRequests(Instant.now());
    if (resetRequest.getStatus() != PasswordResetRequestStatus.PENDING) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "This password reset request is no longer pending review");
    }
    return resetRequest;
  }

  private PasswordResetRequest approvedRequest(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) throw invalidToken();
    PasswordResetRequest resetRequest = requests.findApprovedByTokenHashForUpdate(TokenHashes.sha256(rawToken))
      .orElseThrow(this::invalidToken);
    if (resetRequest.getTokenExpiresAt() == null
      || !resetRequest.getTokenExpiresAt().isAfter(Instant.now())) {
      resetRequest.setStatus(PasswordResetRequestStatus.EXPIRED);
      resetRequest.setTokenHash(null);
      resetRequest.setTokenExpiresAt(null);
      throw invalidToken();
    }
    return resetRequest;
  }

  private String cleanReason(String reason) {
    if (reason == null || reason.isBlank()) return null;
    return reason.trim().replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "");
  }

  private QueueItem toQueueItem(PasswordResetRequest request) {
    User user = request.getUser();
    return new QueueItem(
      request.getId(),
      user.getId(),
      user.getUsername(),
      request.getEmail(),
      user.getFullName(),
      user.getRole(),
      request.getReason(),
      request.getStatus(),
      request.getReviewedBy() == null ? null : request.getReviewedBy().getUsername(),
      request.getReviewNotes(),
      request.getCreatedAt(),
      request.getReviewedAt(),
      request.getTokenExpiresAt(),
      request.getCompletedAt()
    );
  }

  private ResponseStatusException invalidToken() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "This reset link is invalid or expired.");
  }
}
