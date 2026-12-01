package com.campus.events.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campus.events.model.Role;
import com.campus.events.model.User;
import com.campus.events.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = {
  "spring.datasource.url=jdbc:h2:mem:auth;DB_CLOSE_DELAY=-1",
  "spring.datasource.driver-class-name=org.h2.Driver",
  "spring.datasource.username=sa",
  "spring.datasource.password=",
  "spring.jpa.hibernate.ddl-auto=create-drop",
  "spring.flyway.enabled=false",
  "jwt.secret=0123456789abcdef0123456789abcdef",
  "app.seed.enabled=false",
  "app.auth.cookie.secure=false",
  "app.frontend-url=https://frontend.test",
  "app.email-verification.enabled=true",
  "app.email-verification.from=notifications@campus.test"
})
@AutoConfigureMockMvc
class AuthenticationFlowTest {
  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private UserRepository users;

  @Autowired
  private PasswordEncoder passwordEncoder;

  @Autowired
  private ObjectMapper objectMapper;

  @MockBean
  private JavaMailSender mailSender;

  @Test
  void registrationAcceptsShortEmailAsUsernameAndCanSignIn() throws Exception {
    mockMvc.perform(post("/api/auth/register")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
          {"username":"campus1@gmail.com","email":"campus1@gmail.com","password":"TestPassword1!","role":"ATTENDEE"}
          """))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Check your email")));

    ArgumentCaptor<SimpleMailMessage> messageCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(mailSender).send(messageCaptor.capture());
    Matcher tokenMatch = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(messageCaptor.getValue().getText());
    assertTrue(tokenMatch.find());

    mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
          {"email":"campus1@gmail.com","password":"TestPassword1!"}
          """))
      .andExpect(status().isForbidden());

    mockMvc.perform(post("/api/auth/verify-email")
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(java.util.Map.of("token", tokenMatch.group(1)))))
      .andExpect(status().isOk());

    mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
          {"email":"campus1@gmail.com","password":"TestPassword1!"}
          """))
      .andExpect(status().isOk())
      .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")));
  }

  @Test
  void loginSetsHttpOnlyCookieThatAuthenticatesMeEndpoint() throws Exception {
    String password = "TestPassword1!";
    User user = new User();
    user.setUsername("test_attendee");
    user.setEmail("test.attendee@campus.edu");
    user.setPassword(passwordEncoder.encode(password));
    user.setRole(Role.ATTENDEE);
    users.saveAndFlush(user);

    MvcResult login = mockMvc.perform(post("/api/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""
          {"email":"test.attendee@campus.edu","password":"TestPassword1!"}
          """))
      .andExpect(status().isOk())
      .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
      .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Lax")))
      .andReturn();

    String token = objectMapper.readTree(login.getResponse().getContentAsString())
      .path("accessToken")
      .asText();
    mockMvc.perform(get("/api/me").cookie(new Cookie("campus_session", token)))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.user.username").value("test_attendee"));

    mockMvc.perform(get("/api/ticket-orders").cookie(new Cookie("campus_session", token)))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$").isArray());
  }

  @Test
  void protectedEndpointsRejectAnonymousRequests() throws Exception {
    mockMvc.perform(get("/api/me"))
      .andExpect(status().isUnauthorized());
    mockMvc.perform(post("/api/ticket-orders")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{}"))
      .andExpect(status().isUnauthorized());
  }

  @Test
  void publishedEventsRemainPublic() throws Exception {
    mockMvc.perform(get("/api/campus-events/published"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$").isArray());
  }

  @Test
  void attendeesAndOrganizersCanCreateEventsWithInitialTiers() throws Exception {
    for (Role role : List.of(Role.ATTENDEE, Role.EVENT_ORGANIZER)) {
      String rolePrefix = role == Role.ATTENDEE ? "attendee" : "organizer";
      String suffix = rolePrefix + UUID.randomUUID().toString().substring(0, 6);
      User user = new User();
      user.setUsername(suffix);
      user.setEmail(suffix + "@campus.test");
      user.setPassword(passwordEncoder.encode("TestPassword1!"));
      user.setRole(role);
      user.setEmailVerified(true);
      users.saveAndFlush(user);

      MvcResult login = mockMvc.perform(post("/api/auth/login")
          .contentType(MediaType.APPLICATION_JSON)
          .content(objectMapper.writeValueAsString(java.util.Map.of(
            "email", user.getEmail(),
            "password", "TestPassword1!"
          ))))
        .andExpect(status().isOk())
        .andReturn();
      String token = objectMapper.readTree(login.getResponse().getContentAsString())
        .path("accessToken").asText();

      mockMvc.perform(post("/api/campus-events")
          .cookie(new Cookie("campus_session", token))
          .contentType(MediaType.APPLICATION_JSON)
          .content("""
            {
              "title":"Owner-created event",
              "description":"A campus event created by its owner.",
              "venue":"Main Hall",
              "startAt":"2027-01-10T09:00:00Z",
              "endAt":"2027-01-10T12:00:00Z",
              "tiers":[{"name":"General","priceInCentavos":10000,"capacity":40}]
            }
            """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
        .andExpect(jsonPath("$.tiers[0].priceInCentavos").value(10000))
        .andExpect(jsonPath("$.tiers[0].capacity").value(40));
    }
  }
}
