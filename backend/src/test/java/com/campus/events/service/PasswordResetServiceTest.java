package com.campus.events.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.campus.events.dto.PasswordResetDtos;
import com.campus.events.model.PasswordResetRequest;
import com.campus.events.model.PasswordResetRequestStatus;
import com.campus.events.model.Role;
import com.campus.events.model.User;
import com.campus.events.repository.PasswordResetRequestRepository;
import com.campus.events.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {
  @Mock private PasswordResetRequestRepository requests;
  @Mock private UserRepository users;
  @Mock private PasswordEncoder passwordEncoder;
  @Mock private CaptchaService captcha;
  @Mock private EmailVerificationService email;
  private PasswordResetService service;

  @BeforeEach
  void setUp() {
    service = new PasswordResetService(
      requests,
      users,
      passwordEncoder,
      captcha,
      email,
      "https://events.example.test"
    );
  }

  @Test
  void unknownEmailGetsTheSamePublicResponseWithoutCreatingARequest() {
    when(users.findByEmailForUpdate("unknown@campus.test")).thenReturn(Optional.empty());

    var response = service.request(new PasswordResetDtos.Request(
      "unknown@campus.test",
      "I cannot sign in",
      "captcha"
    ));

    assertTrue(response.message().contains("If the account is eligible"));
    verify(captcha).verify("captcha");
    verify(requests, never()).save(any(PasswordResetRequest.class));
  }

  @Test
  void requestForExistingAccountCreatesOnlyOnePendingReview() {
    User user = user();
    when(users.findByEmailForUpdate(user.getEmail())).thenReturn(Optional.of(user));
    when(requests.findFirstByUser_IdAndStatusInOrderByCreatedAtDesc(
      user.getId(),
      java.util.List.of(PasswordResetRequestStatus.PENDING, PasswordResetRequestStatus.APPROVED)
    )).thenReturn(Optional.empty());
    when(requests.save(any(PasswordResetRequest.class)))
      .thenAnswer(invocation -> invocation.getArgument(0));

    service.request(new PasswordResetDtos.Request(user.getEmail(), "<please help>", null));

    var captor = org.mockito.ArgumentCaptor.forClass(PasswordResetRequest.class);
    verify(requests).save(captor.capture());
    assertEquals("PENDING", captor.getValue().getStatus().name());
    assertEquals("<please help>", captor.getValue().getReason());
  }

  @Test
  void successfulResetChangesPasswordInvalidatesSessionsAndConsumesToken() {
    String rawToken = "one-time-token";
    User user = user();
    user.setPassword("old-hash");
    PasswordResetRequest request = new PasswordResetRequest();
    request.setUser(user);
    request.setStatus(PasswordResetRequestStatus.APPROVED);
    request.setTokenHash(TokenHashes.sha256(rawToken));
    request.setTokenExpiresAt(Instant.now().plusSeconds(1200));
    when(requests.findApprovedByTokenHashForUpdate(TokenHashes.sha256(rawToken)))
      .thenReturn(Optional.of(request));
    when(users.findByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
    when(passwordEncoder.encode("NewPassword1!")).thenReturn("new-hash");

    service.reset(new PasswordResetDtos.Reset(rawToken, "NewPassword1!"));

    assertEquals("new-hash", user.getPassword());
    assertTrue(user.hasLocalPassword());
    assertEquals(1, user.getTokenVersion());
    assertEquals(PasswordResetRequestStatus.COMPLETED, request.getStatus());
    assertEquals(null, request.getTokenHash());
    assertEquals(null, request.getTokenExpiresAt());
  }

  private User user() {
    User user = new User();
    user.setId(UUID.randomUUID());
    user.setUsername("campus_user");
    user.setEmail("user@campus.test");
    user.setRole(Role.ATTENDEE);
    return user;
  }
}
