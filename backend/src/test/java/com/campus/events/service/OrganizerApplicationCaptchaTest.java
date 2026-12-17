package com.campus.events.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.campus.events.dto.OrganizerApplicationDtos.SubmitRequest;
import com.campus.events.model.OrganizationType;
import com.campus.events.model.Role;
import com.campus.events.model.User;
import com.campus.events.repository.OrganizerApplicationRepository;
import com.campus.events.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class OrganizerApplicationCaptchaTest {
  @Test
  void rejectsApplicationBeforePersistenceWhenCaptchaTokenIsMissing() {
    OrganizerApplicationRepository applications = mock(OrganizerApplicationRepository.class);
    UserRepository users = mock(UserRepository.class);
    EmailVerificationService email = mock(EmailVerificationService.class);
    CaptchaService captcha = new CaptchaService(
      true,
      "google-recaptcha-v2",
      "test-secret",
      "https://www.google.com/recaptcha/api/siteverify",
      new ObjectMapper()
    );
    OrganizerApplicationService service =
      new OrganizerApplicationService(applications, users, email, captcha);
    User actor = new User();
    actor.setRole(Role.ATTENDEE);
    SubmitRequest request = new SubmitRequest(
      "Campus Organization",
      OrganizationType.USG,
      "President",
      "student-123",
      "https://files.example.test/endorsement.pdf",
      "Requesting organizer access",
      null
    );

    ResponseStatusException exception = assertThrows(
      ResponseStatusException.class,
      () -> service.submit(request, actor)
    );

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    verifyNoInteractions(applications, users, email);
  }
}
