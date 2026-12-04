package com.showpass.interfaces.rest.controller;

import com.showpass.application.dto.auth.AuthSessionResult;
import com.showpass.application.dto.auth.LoginUserCommand;
import com.showpass.application.dto.auth.RegisterUserCommand;
import com.showpass.application.usecase.auth.LoginUseCase;
import com.showpass.application.usecase.auth.LogoutEverywhereUseCase;
import com.showpass.application.usecase.auth.LogoutUseCase;
import com.showpass.application.usecase.auth.PasswordResetUseCase;
import com.showpass.application.usecase.auth.RefreshTokenUseCase;
import com.showpass.application.usecase.auth.RegisterUserUseCase;
import com.showpass.domain.model.AuthMethod;
import com.showpass.infrastructure.config.ShowPassProperties;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.AuthResponse;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.ForgotPasswordRequest;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.GenericMessageResponse;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.GoogleAuthRequest;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.LoginRequest;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.RegisterRequest;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.ResetPasswordRequest;
import com.showpass.interfaces.rest.dto.auth.AuthDtos.UserProfileResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Arrays;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST controller exposing registration, login, token rotation, logout, and password reset. */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Authentication and session endpoints")
public class AuthController {

  public static final String REFRESH_COOKIE_NAME = "showpass_refresh";

  private final RegisterUserUseCase registerUseCase;
  private final LoginUseCase loginUseCase;
  private final RefreshTokenUseCase refreshUseCase;
  private final LogoutUseCase logoutUseCase;
  private final LogoutEverywhereUseCase logoutEverywhereUseCase;
  private final PasswordResetUseCase passwordResetUseCase;
  private final ShowPassProperties properties;

  public AuthController(
      RegisterUserUseCase registerUseCase,
      LoginUseCase loginUseCase,
      RefreshTokenUseCase refreshUseCase,
      LogoutUseCase logoutUseCase,
      LogoutEverywhereUseCase logoutEverywhereUseCase,
      PasswordResetUseCase passwordResetUseCase,
      ShowPassProperties properties) {
    this.registerUseCase = registerUseCase;
    this.loginUseCase = loginUseCase;
    this.refreshUseCase = refreshUseCase;
    this.logoutUseCase = logoutUseCase;
    this.logoutEverywhereUseCase = logoutEverywhereUseCase;
    this.passwordResetUseCase = passwordResetUseCase;
    this.properties = properties;
  }

  @PostMapping("/register")
  @Operation(summary = "Register a new user account")
  public ResponseEntity<AuthResponse> register(
      @Valid @RequestBody RegisterRequest request,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    AuthSessionResult session =
        registerUseCase.execute(
            new RegisterUserCommand(
                request.fullName(),
                request.email(),
                request.password(),
                request.phone(),
                request.savedCityId(),
                clientIp(httpRequest)));
    writeRefreshCookie(httpResponse, session);
    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(session));
  }

  @PostMapping("/login")
  @Operation(summary = "Sign in with email and password")
  public ResponseEntity<AuthResponse> login(
      @Valid @RequestBody LoginRequest request,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    AuthSessionResult session =
        loginUseCase.execute(
            new LoginUserCommand(
                AuthMethod.PASSWORD,
                request.email(),
                request.password(),
                null,
                null,
                request.keepSignedInOrDefault(),
                clientIp(httpRequest)));
    writeRefreshCookie(httpResponse, session);
    return ResponseEntity.ok(toResponse(session));
  }

  @PostMapping("/google")
  @Operation(summary = "Sign in with Google OAuth ID token")
  public ResponseEntity<AuthResponse> googleLogin(
      @RequestBody GoogleAuthRequest request,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    AuthSessionResult session =
        loginUseCase.execute(
            new LoginUserCommand(
                AuthMethod.GOOGLE,
                null,
                null,
                request.idToken(),
                request.authorizationCode(),
                true,
                clientIp(httpRequest)));
    writeRefreshCookie(httpResponse, session);
    return ResponseEntity.ok(toResponse(session));
  }

  @PostMapping("/refresh")
  @Operation(summary = "Rotate refresh token cookie and issue a fresh JWT access token")
  public ResponseEntity<AuthResponse> refresh(
      HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
    String rawRefresh = extractRefreshCookie(httpRequest);
    AuthSessionResult session = refreshUseCase.execute(rawRefresh, clientIp(httpRequest));
    writeRefreshCookie(httpResponse, session);
    return ResponseEntity.ok(toResponse(session));
  }

  @PostMapping("/logout")
  @Operation(summary = "Revoke current refresh session and access token")
  public ResponseEntity<Void> logout(
      HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
    String rawRefresh = extractRefreshCookie(httpRequest);
    String authHeader = httpRequest.getHeader(HttpHeaders.AUTHORIZATION);
    String bearer =
        (authHeader != null && authHeader.startsWith("Bearer "))
            ? authHeader.substring(7).trim()
            : null;
    logoutUseCase.execute(rawRefresh, bearer);
    clearRefreshCookie(httpResponse);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/logout-all")
  @Operation(summary = "Revoke all active sessions for the authenticated user")
  public ResponseEntity<Void> logoutAll(
      HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
    logoutEverywhereUseCase.execute(clientIp(httpRequest));
    clearRefreshCookie(httpResponse);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/forgot-password")
  @Operation(summary = "Request a password reset email (anti-enumeration response)")
  public ResponseEntity<GenericMessageResponse> forgotPassword(
      @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest httpRequest) {
    passwordResetUseCase.requestReset(request.email(), clientIp(httpRequest));
    return ResponseEntity.accepted()
        .body(
            new GenericMessageResponse(
                "If an account exists for that email, reset instructions have been sent."));
  }

  @PostMapping("/reset-password")
  @Operation(summary = "Complete password reset using single-use reset token")
  public ResponseEntity<GenericMessageResponse> resetPassword(
      @Valid @RequestBody ResetPasswordRequest request, HttpServletRequest httpRequest) {
    passwordResetUseCase.confirmReset(
        request.token(), request.newPassword(), clientIp(httpRequest));
    return ResponseEntity.ok(
        new GenericMessageResponse("Your password has been updated. Please sign in again."));
  }

  private AuthResponse toResponse(AuthSessionResult session) {
    return new AuthResponse(
        session.accessToken(),
        "Bearer",
        session.expiresInSeconds(),
        UserProfileResponse.from(session.user()));
  }

  private void writeRefreshCookie(HttpServletResponse response, AuthSessionResult session) {
    ResponseCookie.ResponseCookieBuilder builder =
        ResponseCookie.from(REFRESH_COOKIE_NAME, session.rawRefreshToken())
            .httpOnly(true)
            .secure(isSecureCookie())
            .sameSite("Lax")
            .path("/api/v1/auth")
            .domain(properties.security().cookieDomain());
    if (session.keepMeSignedIn()) {
      builder.maxAge(Duration.ofSeconds(session.refreshTtlSeconds()));
    }
    response.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
  }

  private void clearRefreshCookie(HttpServletResponse response) {
    ResponseCookie cleared =
        ResponseCookie.from(REFRESH_COOKIE_NAME, "")
            .httpOnly(true)
            .secure(isSecureCookie())
            .sameSite("Lax")
            .path("/api/v1/auth")
            .domain(properties.security().cookieDomain())
            .maxAge(0)
            .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cleared.toString());
  }

  private boolean isSecureCookie() {
    String apiBase = properties.app().apiBaseUrl();
    return apiBase != null && apiBase.startsWith("https://");
  }

  private String extractRefreshCookie(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return null;
    }
    return Arrays.stream(cookies)
        .filter(c -> REFRESH_COOKIE_NAME.equals(c.getName()))
        .map(Cookie::getValue)
        .findFirst()
        .orElse(null);
  }

  private String clientIp(HttpServletRequest request) {
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      return forwarded.split(",")[0].trim();
    }
    return request.getRemoteAddr();
  }
}
