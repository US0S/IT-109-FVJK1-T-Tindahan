package com.campus.events.service;

import com.campus.events.dto.AuthDtos;
import com.campus.events.model.Role;
import com.campus.events.model.User;
import com.campus.events.repository.UserRepository;
import com.campus.events.security.JwtService;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
  private final UserRepository users;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final EmailVerificationService emailVerification;
  private final GoogleAuthService googleAuth;
  private final CaptchaService captcha;

  public AuthService(
    UserRepository users,
    PasswordEncoder passwordEncoder,
    JwtService jwtService,
    EmailVerificationService emailVerification,
    GoogleAuthService googleAuth,
    CaptchaService captcha
  ) {
    this.users = users;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.emailVerification = emailVerification;
    this.googleAuth = googleAuth;
    this.captcha = captcha;
  }

  @Transactional
  public Map<String, Object> register(AuthDtos.RegisterRequest request) {
    captcha.verify(request.captchaToken());
    String username = request.username().toLowerCase(Locale.ROOT);
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    if (users.findByUsername(username).isPresent()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Username is already registered");
    }
    if (users.findByEmail(email).isPresent()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
    }
    if (request.role() == Role.SUPER_ADMIN) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Super Admin registration is not allowed");
    }

    User user = new User();
    user.setUsername(username);
    user.setEmail(email);
    user.setPassword(passwordEncoder.encode(request.password()));
    user.setRole(request.role());
    user.setEmailVerified(false);
    user = users.save(user);
    emailVerification.sendVerification(user);
    return Map.of(
      "message", "Account created. Check your email for a verification link.",
      "user", new AuthDtos.UserResponse(user.getId(), user.getUsername(), user.getEmail(), user.getRole())
    );
  }

  @Transactional(readOnly = true)
  public AuthDtos.AuthResponse authenticate(AuthDtos.LoginRequest request) {
    captcha.verify(request.captchaToken());
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    User user = users.findByEmail(email)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
    if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPassword())) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }
    if (!user.isEmailVerified()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verify your email before signing in");
    }
    return authResponse(user);
  }

  @Transactional
  public AuthDtos.AuthResponse authenticateGoogle(String idToken) {
    return authResponse(googleAuth.verifyAndFindOrCreate(idToken));
  }

  private AuthDtos.AuthResponse authResponse(User user) {
    return new AuthDtos.AuthResponse(
      jwtService.generate(user),
      new AuthDtos.UserResponse(user.getId(), user.getUsername(), user.getEmail(), user.getRole())
    );
  }
}
