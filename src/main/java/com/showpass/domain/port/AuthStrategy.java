package com.showpass.domain.port;

import com.showpass.domain.model.AuthMethod;
import com.showpass.domain.model.UserAccount;

/** Strategy port for authenticating users across different identity providers. */
public interface AuthStrategy {

  AuthMethod method();

  UserAccount authenticate(AuthCredential credential);

  sealed interface AuthCredential permits PasswordCredential, GoogleCredential {}

  record PasswordCredential(String email, String password, String clientIp)
      implements AuthCredential {}

  record GoogleCredential(String idToken, String authorizationCode, String clientIp)
      implements AuthCredential {}
}
