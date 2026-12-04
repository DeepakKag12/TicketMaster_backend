package com.showpass.infrastructure.redis;

import com.showpass.domain.port.RateLimiter;
import java.time.Duration;
import java.util.Objects;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Redis counter rate limiter with automatic expiry. */
@Component
public class RedisRateLimiter implements RateLimiter {

  private final StringRedisTemplate redisTemplate;

  public RedisRateLimiter(StringRedisTemplate redisTemplate) {
    this.redisTemplate = redisTemplate;
  }

  @Override
  public RateLimitResult checkAndConsume(String bucketKey, int maxRequests, Duration window) {
    Long count = redisTemplate.opsForValue().increment(bucketKey);
    long current = count != null ? count : 1L;
    if (current == 1L) {
      redisTemplate.expire(bucketKey, window);
    }
    if (current > maxRequests) {
      Long ttl = redisTemplate.getExpire(bucketKey);
      long retryAfter = (ttl != null && ttl > 0) ? ttl : window.toSeconds();
      return new RateLimitResult(false, 0L, retryAfter);
    }
    return new RateLimitResult(true, Math.max(0L, maxRequests - current), 0L);
  }

  @Override
  public void reset(String bucketKey) {
    redisTemplate.delete(Objects.requireNonNull(bucketKey));
  }
}
