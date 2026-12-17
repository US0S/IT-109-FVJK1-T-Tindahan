package com.campus.events.service;

import com.campus.events.model.Role;
import com.campus.events.model.User;
import com.campus.events.repository.UserRepository;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GoogleAuthService {
  private final UserRepository users;
  private final PasswordEncoder passwordEncoder;
  private final String clientId;
  private final GoogleIdTokenVerifier verifier;

  public GoogleAuthService(
    UserRepository users,
    PasswordEncoder passwordEncoder,
    @Value("${google.client-id:}") String clientId
  ) {
    this.users = users;
    this.passwordEncoder = passwordEncoder;
    this.clientId = clientId.trim();
    this.verifier = this.clientId.isBlank()
      ? null
      : new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
        .setAudience(List.of(this.clientId))
        .build();
  }

  @Transactional
  public User verifyAndFindOrCreate(String rawIdToken) {
    if (verifier == null) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured");
    }
    final GoogleIdToken verifiedToken;
    try {
      verifiedToken = verifier.verify(rawIdToken);
    } catch (GeneralSecurityException | IOException exception) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google token verification is unavailable");
    }
    if (verifiedToken == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google ID token is invalid");
    }

    GoogleIdToken.Payload payload = verifiedToken.getPayload();
    Object audience = payload.get("aud");
    boolean matchingAudience = audience instanceof String value && clientId.equals(value)
      || audience instanceof Collection<?> values && values.contains(clientId);
    long nowSeconds = System.currentTimeMillis() / 1000;
    String issuer = payload.getIssuer();
    if (!matchingAudience
      || issuer == null
      || !List.of("accounts.google.com", "https://accounts.google.com").contains(issuer)
      || payload.getExpirationTimeSeconds() == null
      || payload.getExpirationTimeSeconds() <= nowSeconds
      || !Boolean.TRUE.equals(payload.getEmailVerified())
      || payload.getSubject() == null
      || payload.getSubject().isBlank()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google account could not be verified");
    }

    String tokenEmail = payload.getEmail();
    if (tokenEmail == null || tokenEmail.isBlank()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google account has no verified email address");
    }
    String email = tokenEmail.trim().toLowerCase(Locale.ROOT);

    User user = users.findByEmail(email).orElse(null);
    if (user == null) user = createGoogleUser(email, payload.get("name"));
    if (!user.isActive()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is disabled");
    }
    user.setEmailVerified(true);
    return users.save(user);
  }

  public User verifyExistingIdentity(String rawIdToken) {
    if (verifier == null) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured");
    }
    final GoogleIdToken verifiedToken;
    try {
      verifiedToken = verifier.verify(rawIdToken);
    } catch (GeneralSecurityException | IOException exception) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google ID token is invalid");
    }
    if (verifiedToken == null) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google ID token is invalid");
    }
    String email = verifiedToken.getPayload().getEmail();
    if (email == null || email.isBlank()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google account could not be verified");
    }
    return users.findByEmail(email.trim().toLowerCase(Locale.ROOT))
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google account does not match this user"));
  }

  private User createGoogleUser(String email, Object googleName) {
    User user = new User();
    user.setEmail(email);
    user.setUsername(uniqueUsername(email));
    user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
    user.setHasLocalPassword(false);
    user.setRole(Role.ATTENDEE);
    user.setEmailVerified(true);
    if (googleName instanceof String name && !name.isBlank()) {
      user.setFullName(name);
    }
    return users.save(user);
  }

  private String uniqueUsername(String email) {
    String localPart = email.substring(0, email.indexOf('@'));
    String base = localPart.replaceAll("[^A-Za-z0-9_]", "_");
    if (base.length() < 3) base = (base + "usr").substring(0, 3);
    base = base.substring(0, Math.min(20, base.length()));
    if (users.findByUsername(base).isEmpty()) return base;

    for (int suffix = 1; suffix <= 9999; suffix++) {
      String ending = "_" + suffix;
      String candidate = base.substring(0, Math.min(base.length(), 20 - ending.length())) + ending;
      if (users.findByUsername(candidate).isEmpty()) return candidate;
    }
    throw new ResponseStatusException(HttpStatus.CONFLICT, "Unable to create a unique account name");
  }
}
