package com.campus.events.controller;

import com.campus.events.dto.AuthDtos;
import com.campus.events.model.User;
import com.campus.events.service.AuthService;
import com.campus.events.service.EmailVerificationService;
import com.campus.events.service.PasswordResetService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
  private final AuthService auth;
  private final EmailVerificationService emailVerification;
  private final PasswordResetService passwordResets;
  private final boolean secureCookie;

  public AuthController(
    AuthService auth,
    EmailVerificationService emailVerification,
    PasswordResetService passwordResets,
    @Value("${app.auth.cookie.secure:false}") boolean secureCookie
  ) {
    this.auth = auth;
    this.emailVerification = emailVerification;
    this.passwordResets = passwordResets;
    this.secureCookie = secureCookie;
  }

  @PostMapping("/register")
  public java.util.Map<String, Object> register(@Valid @RequestBody AuthDtos.RegisterRequest request) {
    return auth.register(request);
  }

  @PostMapping("/google")
  public AuthDtos.AuthResponse google(
    @Valid @RequestBody AuthDtos.GoogleLoginRequest request,
    HttpServletResponse response
  ) {
    AuthDtos.AuthResponse result = auth.authenticateGoogle(request.idToken());
    response.addHeader(HttpHeaders.SET_COOKIE, sessionCookie(result.accessToken(), Duration.ofDays(7)).toString());
    return result;
  }

  @PostMapping("/verify-email")
  public java.util.Map<String, String> verifyEmail(
    @Valid @RequestBody AuthDtos.VerifyEmailRequest request
  ) {
    emailVerification.verify(request.token());
    return java.util.Map.of("message", "Email verified. You can now sign in.");
  }

  @PostMapping("/resend-verification")
  public java.util.Map<String, String> resendVerification(
    @Valid @RequestBody AuthDtos.ResendVerificationRequest request
  ) {
    return java.util.Map.of("message", emailVerification.resend(request.email()));
  }

  @PostMapping("/forgot-password")
  public com.campus.events.dto.PasswordResetDtos.RequestResponse requestPasswordReset(
    @Valid @RequestBody com.campus.events.dto.PasswordResetDtos.Request request
  ) {
    return passwordResets.request(request);
  }

  @GetMapping("/reset-password/validate")
  public com.campus.events.dto.PasswordResetDtos.TokenValidation validatePasswordReset(
    @RequestParam String token
  ) {
    return passwordResets.validateToken(token);
  }

  @PostMapping("/reset-password")
  public com.campus.events.dto.PasswordResetDtos.RequestResponse resetPassword(
    @Valid @RequestBody com.campus.events.dto.PasswordResetDtos.Reset request
  ) {
    return passwordResets.reset(request);
  }

  @PostMapping("/login")
  public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest request, HttpServletResponse response) {
    AuthDtos.AuthResponse result = auth.authenticate(request);
    response.addHeader(
      HttpHeaders.SET_COOKIE,
      sessionCookie(result.accessToken(), Duration.ofDays(7)).toString()
    );
    return result;
  }

  @PostMapping("/logout")
  @PreAuthorize("isAuthenticated()")
  public java.util.Map<String, Boolean> logout(HttpServletResponse response) {
    response.addHeader(HttpHeaders.SET_COOKIE, sessionCookie("", Duration.ZERO).toString());
    return java.util.Map.of("success", true);
  }

  @GetMapping("/me")
  @PreAuthorize("isAuthenticated()")
  public java.util.Map<String, Object> me(@AuthenticationPrincipal User user) {
    if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
    return java.util.Map.of("user", new AuthDtos.UserResponse(user.getId(), user.getUsername(), user.getEmail(), user.getRole()));
  }

  private ResponseCookie sessionCookie(String value, Duration maxAge) {
    return ResponseCookie.from("campus_session", value)
      .httpOnly(true)
      .secure(secureCookie)
      .sameSite("Lax")
      .path("/")
      .maxAge(maxAge)
      .build();
  }
}
