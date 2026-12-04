package com.showpass.interfaces.rest.controller;

import com.showpass.application.dto.auth.UpdateProfileCommand;
import com.showpass.application.usecase.auth.UserProfileUseCase;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.UpdateProfileRequest;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.UserProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Authenticated user profile endpoints. */
@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Auth", description = "Authenticated profile endpoints")
@SecurityRequirement(name = "bearerAuth")
public class UserController {

  private final UserProfileUseCase profileUseCase;

  public UserController(UserProfileUseCase profileUseCase) {
    this.profileUseCase = profileUseCase;
  }

  @GetMapping("/me")
  @Operation(summary = "Get authenticated user profile")
  public ResponseEntity<UserProfileResponse> getMe() {
    return ResponseEntity.ok(UserProfileResponse.from(profileUseCase.getMe()));
  }

  @PatchMapping("/me")
  @Operation(summary = "Update authenticated user profile")
  public ResponseEntity<UserProfileResponse> updateMe(
      @Valid @RequestBody UpdateProfileRequest request) {
    var updated =
        profileUseCase.updateMe(
            new UpdateProfileCommand(request.fullName(), request.phone(), request.savedCityId()));
    return ResponseEntity.ok(UserProfileResponse.from(updated));
  }
}
