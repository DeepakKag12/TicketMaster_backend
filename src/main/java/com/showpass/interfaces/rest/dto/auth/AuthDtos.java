package com.showpass.interfaces.rest.dto.auth;

import com.showpass.domain.model.Role;
import com.showpass.domain.model.UserAccount;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {

  private AuthDtos() {}

  public record RegisterRequest(
      @NotBlank @Size(min = 2, max = 100) String fullName,
      @NotBlank @Email String email,
      @NotBlank @Size(min = 8, max = 128) String password,
      @Size(max = 32) String phone,
      UUID savedCityId) {}

  public record LoginRequest(
      @NotBlank @Email String email, @NotBlank String password, Boolean keepMeSignedIn) {
    public boolean keepSignedInOrDefault() {
      return keepMeSignedIn == null || keepMeSignedIn;
    }
  }

  public record GoogleAuthRequest(String idToken, String authorizationCode) {}

  public record ForgotPasswordRequest(@NotBlank @Email String email) {}

  public record ResetPasswordRequest(
      @NotBlank @Size(min = 16, max = 256) String token,
      @NotBlank @Size(min = 8, max = 128) String newPassword) {}

  public record UpdateProfileRequest(
      @NotBlank @Size(min = 2, max = 100) String fullName,
      @Size(max = 32) String phone,
      UUID savedCityId) {}

  public record UserProfileResponse(
      UUID id,
      String fullName,
      String email,
      String phone,
      Role role,
      UUID savedCityId,
      String savedCitySlug,
      String savedCityName,
      Instant createdAt) {
    public static UserProfileResponse from(UserAccount user) {
      return new UserProfileResponse(
          user.id(),
          user.fullName(),
          user.email(),
          user.phone(),
          user.role(),
          user.savedCityId(),
          user.savedCitySlug(),
          user.savedCityName(),
          user.createdAt());
    }
  }

  public record AuthResponse(
      String accessToken, String tokenType, long expiresInSeconds, UserProfileResponse user) {}

  public record GenericMessageResponse(String message) {}

  public record RoleAreaSummaryResponse(
      String area, Role role, String message, long managedEventCount) {}
}
