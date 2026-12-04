package com.showpass.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.TokenSigner;
import com.showpass.infrastructure.config.ShowPassProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Nimbus JOSE JWT implementation signing and verifying HS256 access tokens. */
@Component
public class NimbusJwtTokenSigner implements TokenSigner {

  private final byte[] signingKey;
  private final long accessExpiryMs;
  private final Clock clock;

  public NimbusJwtTokenSigner(ShowPassProperties properties, Clock clock) {
    this.signingKey = deriveKey(properties.security().jwtAccessSecret());
    this.accessExpiryMs = properties.security().jwtAccessExpiryMs();
    this.clock = clock;
  }

  @Override
  public SignedToken issueAccessToken(AuthenticatedPrincipal principal) {
    Instant now = clock.now();
    Instant expiresAt = now.plusMillis(accessExpiryMs);
    String jti = UUID.randomUUID().toString();

    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .subject(principal.userId().toString())
            .claim("email", principal.email())
            .claim("role", principal.role().name())
            .jwtID(jti)
            .issueTime(Date.from(now))
            .expirationTime(Date.from(expiresAt))
            .issuer("showpass-api")
            .build();

    try {
      SignedJWT signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
      signedJwt.sign(new MACSigner(signingKey));
      return new SignedToken(signedJwt.serialize(), jti, expiresAt, accessExpiryMs / 1000L);
    } catch (JOSEException ex) {
      throw new IllegalStateException("Failed to sign JWT access token", ex);
    }
  }

  @Override
  public Optional<VerifiedToken> verifyAccessToken(String token) {
    if (token == null || token.isBlank()) {
      return Optional.empty();
    }
    try {
      SignedJWT signedJwt = SignedJWT.parse(token);
      if (!signedJwt.verify(new MACVerifier(signingKey))) {
        return Optional.empty();
      }
      JWTClaimsSet claims = signedJwt.getJWTClaimsSet();
      Instant now = clock.now();
      Date expiration = claims.getExpirationTime();
      if (expiration == null || expiration.toInstant().isBefore(now)) {
        return Optional.empty();
      }
      UUID userId = UUID.fromString(claims.getSubject());
      String email = claims.getStringClaim("email");
      Role role = Role.valueOf(claims.getStringClaim("role"));
      String jti = claims.getJWTID();
      Instant issuedAt =
          claims.getIssueTime() != null ? claims.getIssueTime().toInstant() : Instant.EPOCH;
      return Optional.of(
          new VerifiedToken(userId, email, role, jti, issuedAt, expiration.toInstant()));
    } catch (ParseException | JOSEException | IllegalArgumentException ex) {
      return Optional.empty();
    }
  }

  private static byte[] deriveKey(String rawSecret) {
    byte[] raw = rawSecret.getBytes(StandardCharsets.UTF_8);
    if (raw.length >= 32) {
      return raw;
    }
    try {
      return MessageDigest.getInstance("SHA-256").digest(raw);
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 unavailable", ex);
    }
  }
}
