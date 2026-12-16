package com.campus.events.controller;

import com.campus.events.model.EmailChangeRequest;
import com.campus.events.model.User;
import com.campus.events.repository.EmailChangeRequestRepository;
import com.campus.events.repository.UserRepository;
import com.campus.events.service.GoogleAuthService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/profile")
@PreAuthorize("isAuthenticated()")
public class ProfileController {
  private static final Duration EMAIL_CHANGE_LIFETIME = Duration.ofMinutes(30);
  private final UserRepository users;
  private final EmailChangeRequestRepository emailChanges;
  private final PasswordEncoder passwordEncoder;
  private final GoogleAuthService googleAuth;
  private final JavaMailSender mailSender;
  private final SecureRandom secureRandom = new SecureRandom();
  private final boolean secureCookie;
  private final boolean emailVerificationEnabled;
  private final String mailFrom;
  private final String frontendUrl;

  public ProfileController(
    UserRepository users,
    EmailChangeRequestRepository emailChanges,
    PasswordEncoder passwordEncoder,
    GoogleAuthService googleAuth,
    JavaMailSender mailSender,
    @Value("${app.auth.cookie.secure:false}") boolean secureCookie,
    @Value("${app.email-verification.enabled:false}") boolean emailVerificationEnabled,
    @Value("${app.email-verification.from:}") String mailFrom,
    @Value("${app.frontend-url:http://localhost:3000}") String frontendUrl
  ) {
    this.users = users;
    this.emailChanges = emailChanges;
    this.passwordEncoder = passwordEncoder;
    this.googleAuth = googleAuth;
    this.mailSender = mailSender;
    this.secureCookie = secureCookie;
    this.emailVerificationEnabled = emailVerificationEnabled;
    this.mailFrom = mailFrom;
    this.frontendUrl = frontendUrl.replaceAll("/+$", "");
  }

  @GetMapping
  public ProfileResponse getProfile(@AuthenticationPrincipal User actor) {
    return response(actor);
  }

  @PatchMapping
  public ProfileResponse updateProfile(
    @Valid @RequestBody ProfileUpdate request,
    @AuthenticationPrincipal User actor
  ) {
    actor.setFullName(trimToNull(request.fullName()));
    actor.setMobileNumber(trimToNull(request.mobileNumber()));
    updateAddress(request.regionCode(), request.regionName(), actor::setRegionCode, actor::setRegionName);
    updateAddress(request.provinceCode(), request.provinceName(), actor::setProvinceCode, actor::setProvinceName);
    updateAddress(request.cityCode(), request.cityName(), actor::setCityCode, actor::setCityName);
    updateAddress(request.barangayCode(), request.barangayName(), actor::setBarangayCode, actor::setBarangayName);
    actor.setUpdatedAt(Instant.now());
    return response(users.save(actor));
  }

  @PostMapping("/email-change")
  public Map<String, String> requestEmailChange(
    @Valid @RequestBody EmailChange request,
    @AuthenticationPrincipal User actor
  ) {
    reauthenticate(actor, request.currentPassword(), request.googleIdToken());
    if (!emailVerificationEnabled || mailFrom.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Email verification is not configured");
    }
    String newEmail = request.newEmail().trim().toLowerCase(Locale.ROOT);
    if (newEmail.equalsIgnoreCase(actor.getEmail())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The new email is already in use by this account");
    }
    if (users.findByEmail(newEmail).isPresent()
      || emailChanges.existsByNewEmailAndUsedAtIsNull(newEmail)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered or pending confirmation");
    }

    Instant now = Instant.now();
    emailChanges.findByUser_IdAndUsedAtIsNull(actor.getId()).forEach(token -> token.setUsedAt(now));
    byte[] tokenBytes = new byte[32];
    secureRandom.nextBytes(tokenBytes);
    String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
    EmailChangeRequest change = new EmailChangeRequest();
    change.setUser(actor);
    change.setNewEmail(newEmail);
    change.setTokenHash(hash(rawToken));
    change.setExpiresAt(now.plus(EMAIL_CHANGE_LIFETIME));
    emailChanges.save(change);

    String link = frontendUrl + "/profile?emailToken=" + rawToken;
    sendMail(newEmail, "Confirm your Campus Events email change",
      "Confirm this email address within 30 minutes:\n\n" + link);
    if (actor.getEmail() != null && !actor.getEmail().isBlank()) {
      sendMail(actor.getEmail(), "Campus Events email change requested",
        "A request was made to change the email address on your account. If this was not you, secure your account immediately.");
    }
    return Map.of("message", "Confirmation instructions were sent to the new email address.");
  }

  @PostMapping("/email-change/confirm")
  public Map<String, String> confirmEmailChange(
    @Valid @RequestBody EmailConfirmation request,
    @AuthenticationPrincipal User actor
  ) {
    EmailChangeRequest change = emailChanges.findByTokenHashAndUsedAtIsNull(hash(request.token()))
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email confirmation link is invalid or expired"));
    Instant now = Instant.now();
    if (!change.getExpiresAt().isAfter(now) || !change.getUser().getId().equals(actor.getId())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email confirmation link is invalid or expired");
    }
    if (users.findByEmail(change.getNewEmail()).isPresent()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
    }
    actor.setEmail(change.getNewEmail());
    actor.setEmailVerified(true);
    actor.setTokenVersion(actor.getTokenVersion() + 1);
    actor.setUpdatedAt(now);
    change.setUsedAt(now);
    users.save(actor);
    return Map.of("message", "Email address updated. Sign in again to continue.");
  }

  @PostMapping("/password")
  public Map<String, String> changePassword(
    @Valid @RequestBody PasswordChange request,
    @AuthenticationPrincipal User actor,
    HttpServletResponse response
  ) {
    reauthenticate(actor, request.currentPassword(), request.googleIdToken());
    actor.setPassword(passwordEncoder.encode(request.newPassword()));
    actor.setHasLocalPassword(true);
    actor.setTokenVersion(actor.getTokenVersion() + 1);
    actor.setUpdatedAt(Instant.now());
    users.save(actor);
    clearSessionCookie(response);
    return Map.of("message", "Password updated. Sign in again to continue.");
  }

  @DeleteMapping
  public Map<String, String> deactivate(
    @Valid @RequestBody DeactivateAccount request,
    @AuthenticationPrincipal User actor,
    HttpServletResponse response
  ) {
    if (!"DELETE".equals(request.confirmation())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type DELETE to confirm account deactivation");
    }
    reauthenticate(actor, request.currentPassword(), request.googleIdToken());
    actor.setActive(false);
    actor.setTokenVersion(actor.getTokenVersion() + 1);
    actor.setUpdatedAt(Instant.now());
    users.save(actor);
    clearSessionCookie(response);
    return Map.of("message", "Account deactivated. Order and payment history is retained.");
  }

  private void reauthenticate(User actor, String currentPassword, String googleIdToken) {
    if (actor.hasLocalPassword()) {
      if (currentPassword == null || !passwordEncoder.matches(currentPassword, actor.getPassword())) {
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Current password is incorrect");
      }
      return;
    }
    if (googleIdToken == null || googleIdToken.isBlank()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Recent Google sign-in is required");
    }
    User verified = googleAuth.verifyExistingIdentity(googleIdToken);
    if (!verified.getId().equals(actor.getId())) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google account does not match this user");
    }
  }

  private ProfileResponse response(User actor) {
    return new ProfileResponse(
      actor.getId(),
      actor.getUsername(),
      actor.getEmail(),
      actor.isEmailVerified(),
      actor.hasLocalPassword(),
      actor.getFullName(),
      actor.getMobileNumber(),
      actor.getRegionCode(),
      actor.getRegionName(),
      actor.getProvinceCode(),
      actor.getProvinceName(),
      actor.getCityCode(),
      actor.getCityName(),
      actor.getBarangayCode(),
      actor.getBarangayName()
    );
  }

  private String trimToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private void updateAddress(
    String code,
    String name,
    java.util.function.Consumer<String> codeSetter,
    java.util.function.Consumer<String> nameSetter
  ) {
    String normalizedCode = trimToNull(code);
    String normalizedName = trimToNull(name);
    if ((normalizedCode == null) != (normalizedName == null)
      || (normalizedCode != null
        && (normalizedCode.length() != 9 || !normalizedCode.chars().allMatch(Character::isDigit)))) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid PSGC address for every selected level");
    }
    codeSetter.accept(normalizedCode);
    nameSetter.accept(normalizedName);
  }

  private void sendMail(String recipient, String subject, String body) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(mailFrom);
    message.setTo(recipient);
    message.setSubject(subject);
    message.setText(body);
    mailSender.send(message);
  }

  private String hash(String token) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
        .digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is unavailable", exception);
    }
  }

  private void clearSessionCookie(HttpServletResponse response) {
    response.addHeader(
      HttpHeaders.SET_COOKIE,
      ResponseCookie.from("campus_session", "")
        .httpOnly(true)
        .secure(secureCookie)
        .sameSite("Lax")
        .path("/")
        .maxAge(Duration.ZERO)
        .build()
        .toString()
    );
  }

  public record ProfileResponse(
    UUID id,
    String username,
    String email,
    boolean emailVerified,
    boolean hasLocalPassword,
    String fullName,
    String mobileNumber,
    String regionCode,
    String regionName,
    String provinceCode,
    String provinceName,
    String cityCode,
    String cityName,
    String barangayCode,
    String barangayName
  ) {}

  public record ProfileUpdate(
    @Size(max = 120) String fullName,
    @Size(max = 30) @Pattern(regexp = "^[+0-9 ()-]*$") String mobileNumber,
    String regionCode,
    String regionName,
    String provinceCode,
    String provinceName,
    String cityCode,
    String cityName,
    String barangayCode,
    String barangayName
  ) {}

  public record EmailChange(
    @NotBlank @Email @Size(max = 150) String newEmail,
    String currentPassword,
    @Size(max = 8192) String googleIdToken
  ) {}

  public record EmailConfirmation(@NotBlank @Size(max = 128) String token) {}

  public record PasswordChange(
    String currentPassword,
    @Size(max = 8192) String googleIdToken,
    @NotBlank @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)[A-Za-z\\d@$!%*?&#]{8,64}$") String newPassword
  ) {}

  public record DeactivateAccount(
    @NotBlank String confirmation,
    String currentPassword,
    @Size(max = 8192) String googleIdToken
  ) {}
}
