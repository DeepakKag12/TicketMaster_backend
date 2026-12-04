package com.showpass.application.usecase.auth;

import com.showpass.application.dto.auth.UpdateProfileCommand;
import com.showpass.domain.exception.BusinessRuleException;
import com.showpass.domain.exception.ResourceNotFoundException;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.AuthUserStore;
import com.showpass.domain.port.Authorizer;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Retrieves and updates the authenticated caller's profile settings. */
@Service
public class UserProfileUseCase {

  private final Authorizer authorizer;
  private final AuthUserStore userStore;

  public UserProfileUseCase(Authorizer authorizer, AuthUserStore userStore) {
    this.authorizer = authorizer;
    this.userStore = userStore;
  }

  @Transactional(readOnly = true)
  public UserAccount getMe() {
    UUID userId = authorizer.requireCurrentUserId();
    return userStore
        .findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("User profile not found."));
  }

  @Transactional
  public UserAccount updateMe(UpdateProfileCommand command) {
    UUID userId = authorizer.requireCurrentUserId();
    if (command.savedCityId() != null && !userStore.cityExists(command.savedCityId())) {
      throw new BusinessRuleException("Selected city does not exist.");
    }
    String phone =
        (command.phone() == null || command.phone().isBlank()) ? null : command.phone().trim();
    return userStore.updateProfile(userId, command.fullName().trim(), phone, command.savedCityId());
  }
}
