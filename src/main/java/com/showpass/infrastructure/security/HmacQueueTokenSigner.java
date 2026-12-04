package com.showpass.infrastructure.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.showpass.domain.model.WaitingRoomModels.QueueAdmissionClaims;
import com.showpass.domain.port.QueueTokenSigner;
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

/** Signs and verifies short-lived HS256 queue admission tokens bound to (showtimeId, userId). */
@Component
public class HmacQueueTokenSigner implements QueueTokenSigner {

  private final byte[] signingKey;

  public HmacQueueTokenSigner(ShowPassProperties properties) {
    String raw = properties.security().jwtAccessSecret() + ":queue-admission";
    this.signingKey = sha256(raw);
  }

  @Override
  public String issueAdmissionToken(UUID showtimeId, UUID userId, Instant expiresAt) {
    UUID jti = UUID.randomUUID();
    Instant now = Instant.now();
    JWTClaimsSet claims =
        new JWTClaimsSet.Builder()
            .subject(userId.toString())
            .claim("showtimeId", showtimeId.toString())
            .claim("kind", "QUEUE_ADMISSION")
            .jwtID(jti.toString())
            .issueTime(Date.from(now))
            .expirationTime(Date.from(expiresAt))
            .build();
    try {
      SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
      jwt.sign(new MACSigner(signingKey));
      return jwt.serialize();
    } catch (JOSEException ex) {
      throw new IllegalStateException("Failed to sign queue admission token", ex);
    }
  }

  @Override
  public Optional<QueueAdmissionClaims> verifyAdmissionToken(
      String token, UUID expectedShowtimeId, UUID expectedUserId, Instant now) {
    if (token == null || token.isBlank()) {
      return Optional.empty();
    }
    try {
      SignedJWT jwt = SignedJWT.parse(token.trim());
      if (!jwt.verify(new MACVerifier(signingKey))) {
        return Optional.empty();
      }
      JWTClaimsSet claims = jwt.getJWTClaimsSet();
      if (!"QUEUE_ADMISSION".equals(claims.getStringClaim("kind"))) {
        return Optional.empty();
      }
      Date exp = claims.getExpirationTime();
      if (exp == null || !exp.toInstant().isAfter(now)) {
        return Optional.empty();
      }
      UUID userId = UUID.fromString(claims.getSubject());
      UUID showtimeId = UUID.fromString(claims.getStringClaim("showtimeId"));
      if (!showtimeId.equals(expectedShowtimeId) || !userId.equals(expectedUserId)) {
        return Optional.empty();
      }
      Instant issuedAt = claims.getIssueTime() != null ? claims.getIssueTime().toInstant() : now;
      UUID jti = claims.getJWTID() != null ? UUID.fromString(claims.getJWTID()) : UUID.randomUUID();
      return Optional.of(
          new QueueAdmissionClaims(showtimeId, userId, issuedAt, exp.toInstant(), jti));
    } catch (ParseException | JOSEException | IllegalArgumentException ex) {
      return Optional.empty();
    }
  }

  private static byte[] sha256(String raw) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
