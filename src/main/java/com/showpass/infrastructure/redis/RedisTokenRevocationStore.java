package com.showpass.infrastructure.redis;

import com.showpass.domain.port.Clock;
import com.showpass.domain.port.TokenRevocationStore;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Redis-backed revocation store for JWT JTIs and per-user logout-everywhere cutoffs. */
@Component
public class RedisTokenRevocationStore implements TokenRevocationStore {

  private static final String JTI_PREFIX = "auth:revoked-jti:";
  private static final String USER_BEFORE_PREFIX = "auth:revoked-before:";
  private static final Duration WATERMARK_TTL = Duration.ofHours(2);

  private final StringRedisTemplate redisTemplate;
  private final Clock clock;

  public RedisTokenRevocationStore(StringRedisTemplate redisTemplate, Clock clock) {
    this.redisTemplate = redisTemplate;
    this.clock = clock;
  }

  @Override
  public void revokeAccessToken(String jti, Instant expiresAt) {
    Duration ttl = Duration.between(clock.now(), expiresAt);
    if (ttl.isNegative() || ttl.isZero()) {
      return;
    }
    redisTemplate.opsForValue().set(JTI_PREFIX + jti, "1", ttl);
  }

  @Override
  public boolean isAccessTokenRevoked(String jti) {
    return Boolean.TRUE.equals(redisTemplate.hasKey(JTI_PREFIX + jti));
  }

  @Override
  public void revokeAllUserTokensBefore(UUID userId, Instant cutoff) {
    redisTemplate
        .opsForValue()
        .set(USER_BEFORE_PREFIX + userId, String.valueOf(cutoff.toEpochMilli()), WATERMARK_TTL);
  }

  @Override
  public boolean isUserTokenRevokedBefore(UUID userId, Instant issuedAt) {
    String raw = redisTemplate.opsForValue().get(USER_BEFORE_PREFIX + userId);
    if (raw == null) {
      return false;
    }
    long cutoffMillis = Long.parseLong(raw);
    return issuedAt.toEpochMilli() < cutoffMillis;
  }
}
