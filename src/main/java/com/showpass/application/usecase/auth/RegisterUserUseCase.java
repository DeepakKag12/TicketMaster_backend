package com.showpass.application.usecase.auth;

import com.showpass.application.dto.auth.AuthSessionResult;
import com.showpass.application.dto.auth.RegisterUserCommand;
import com.showpass.application.service.AuthSessionIssuer;
import com.showpass.domain.exception.BusinessRuleException;
import com.showpass.domain.exception.ConflictException;
import com.showpass.domain.model.Role;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.AuthUserStore;
import com.showpass.domain.port.PasswordHasher;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registers a new fan account with Argon2 password hashing and issues initial tokens. */
@Service
public class RegisterUserUseCase {

  private final AuthUserStore userStore;
  private final PasswordHasher passwordHasher;
  private final AuthSessionIssuer sessionIssuer;
  private final AuditLogger auditLogger;

  public RegisterUserUseCase(
      AuthUserStore userStore,
      PasswordHasher passwordHasher,
      AuthSessionIssuer sessionIssuer,
      AuditLogger auditLogger) {
    this.userStore = userStore;
    this.passwordHasher = passwordHasher;
    this.sessionIssuer = sessionIssuer;
    this.auditLogger = auditLogger;
  }

  @Transactional
  public AuthSessionResult execute(RegisterUserCommand command) {
    String email = command.email().trim().toLowerCase(Locale.ROOT);
    if (userStore.existsByEmail(email)) {
      throw new ConflictException("Unable to register with the provided details.");
    }
    if (command.savedCityId() != null && !userStore.cityExists(command.savedCityId())) {
      throw new BusinessRuleException("Selected city does not exist.");
    }

    String passwordHash = passwordHasher.hash(command.password());
    UserAccount created =
        userStore.createUser(
            command.fullName().trim(),
            email,
            passwordHash,
            normalizePhone(command.phone()),
            Role.USER,
            command.savedCityId());

    auditLogger.log(
        created.id(),
        "AUTH_REGISTER",
        "USER",
        created.id(),
        Map.of("method", "PASSWORD"),
        command.clientIp());

    return sessionIssuer.issueNewSession(created, true);
  }

  private String normalizePhone(String phone) {
    return (phone == null || phone.isBlank()) ? null : phone.trim();
  }
}
