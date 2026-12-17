package com.campus.events.dto;

import com.campus.events.model.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public class AuthDtos {
  public record RegisterRequest(
    @NotBlank @Pattern(
      regexp = "^(?:[A-Za-z0-9_]{3,20}|(?=.{3,20}$)[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*)$",
      message = "Username must be a username or an email address no longer than 20 characters"
    ) String username,
    @NotBlank @Pattern(regexp = "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*$", message = "Invalid email") String email,
    @NotBlank @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)[A-Za-z\\d@$!%*?&#]{8,64}$", message = "Invalid password") String password,
    @NotNull Role role,
    String captchaToken
  ) {}

  public record LoginRequest(
    @NotBlank @Pattern(regexp = "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*$", message = "Invalid email") String email,
    @NotBlank @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)[A-Za-z\\d@$!%*?&#]{8,64}$", message = "Invalid password") String password,
    String captchaToken
  ) {}

  public record GoogleLoginRequest(@NotBlank @Size(max = 8192) String idToken) {}
  public record VerifyEmailRequest(@NotBlank @Size(max = 128) String token) {}
  public record ResendVerificationRequest(@NotBlank @Email String email) {}

  public record AuthResponse(String accessToken, UserResponse user) {}
  public record UserResponse(java.util.UUID id, String username, String email, Role role) {}
}
