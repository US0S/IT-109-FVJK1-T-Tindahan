package com.campus.events.service;

import com.campus.events.model.EmailVerificationToken;
import com.campus.events.model.User;
import com.campus.events.repository.EmailVerificationTokenRepository;
import com.campus.events.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EmailVerificationService {
  private static final Duration TOKEN_LIFETIME = Duration.ofHours(24);
  private final EmailVerificationTokenRepository tokens;
  private final UserRepository users;
  private final JavaMailSender mailSender;
  private final SecureRandom secureRandom = new SecureRandom();
  private final boolean enabled;
  private final String from;
  private final String frontendUrl;

  public EmailVerificationService(
    EmailVerificationTokenRepository tokens,
    UserRepository users,
    JavaMailSender mailSender,
    @Value("${app.email-verification.enabled:false}") boolean enabled,
    @Value("${app.email-verification.from:}") String from,
    @Value("${app.frontend-url:http://127.0.0.1:3000}") String frontendUrl
  ) {
    this.tokens = tokens;
    this.users = users;
    this.mailSender = mailSender;
    this.enabled = enabled;
    this.from = from;
    this.frontendUrl = frontendUrl;
  }

  @Transactional
  public void sendVerification(User user) {
    if (!enabled || from.isBlank()) {
      throw new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "Email verification is not configured. Contact the administrator."
      );
    }

    Instant now = Instant.now();
    tokens.findByUser_IdAndUsedAtIsNull(user.getId()).forEach(token -> token.setUsedAt(now));
    byte[] randomToken = new byte[32];
    secureRandom.nextBytes(randomToken);
    String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomToken);

    EmailVerificationToken token = new EmailVerificationToken();
    token.setUser(user);
    token.setTokenHash(TokenHashes.sha256(rawToken));
    token.setExpiresAt(now.plus(TOKEN_LIFETIME));
    tokens.save(token);

    String link = frontendUrl.replaceAll("/+$", "") + "/verify-email?token=" + rawToken;
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(user.getEmail());
    message.setSubject("Verify your Campus Events account");
    message.setText("Verify your email within 24 hours by opening this link:\n\n" + link);
    mailSender.send(message);
  }

  @Transactional
  public void verify(String rawToken) {
    EmailVerificationToken token = tokens.findByTokenHashAndUsedAtIsNull(TokenHashes.sha256(rawToken))
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Verification link is invalid or expired"));
    Instant now = Instant.now();
    if (!token.getExpiresAt().isAfter(now)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Verification link is invalid or expired");
    }
    token.getUser().setEmailVerified(true);
    token.setUsedAt(now);
  }

  @Transactional
  public String resend(String email) {
    if (!enabled || from.isBlank()) {
      throw new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "Email verification is not configured. Contact the administrator."
      );
    }
    String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
    users.findByEmail(normalizedEmail)
      .filter(user -> !user.isEmailVerified())
      .ifPresent(this::sendVerification);
    return "If the address belongs to an unverified account, a new link has been sent.";
  }

  public void sendOrganizerApplicationDecision(
    User user,
    com.campus.events.model.OrganizerApplicationStatus status,
    String reviewNotes
  ) {
    if (!enabled || from.isBlank()) return;
    if (user.getEmail() == null || user.getEmail().isBlank()) return;
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(user.getEmail());
    message.setSubject("Campus Events organizer application " + status.name().toLowerCase(Locale.ROOT));
    message.setText("Your organizer application was " + status.name().toLowerCase(Locale.ROOT)
      + (reviewNotes == null || reviewNotes.isBlank() ? "." : ".\n\nReview notes:\n" + reviewNotes));
    mailSender.send(message);
  }

  public void sendPasswordResetLink(String email, String link) {
    if (!enabled || from.isBlank()) {
      throw new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "Password reset email is not configured. Contact the administrator."
      );
    }
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(email);
    message.setSubject("Your Campus Events password reset link");
    message.setText(
      "A Super Admin approved your password reset request.\n\n"
        + "Set a new password within one hour by opening this link:\n\n"
        + link
        + "\n\nIf you did not request this change, contact the campus administrator."
    );
    try {
      mailSender.send(message);
    } catch (org.springframework.mail.MailException exception) {
      throw new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "The password reset email could not be sent. Please try again later."
      );
    }
  }
}
