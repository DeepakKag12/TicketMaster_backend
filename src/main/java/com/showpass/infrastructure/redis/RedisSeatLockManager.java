package com.showpass.infrastructure.redis;

import com.showpass.domain.port.SeatLockManager;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Layer-1 Redis fast gate executing atomic all-or-nothing batch seat locking via Lua scripts. Fails
 * open to Layer-2 PostgreSQL if Redis is unreachable or flushed.
 */
@Component
public class RedisSeatLockManager implements SeatLockManager {

  private static final Logger log = LoggerFactory.getLogger(RedisSeatLockManager.class);

  private static final String ACQUIRE_LUA =
      """
      local owner = ARGV[1]
      local ttl = tonumber(ARGV[2])
      local conflicts = {}
      for i, key in ipairs(KEYS) do
        local current = redis.call('GET', key)
        if current and current ~= owner then
          table.insert(conflicts, tostring(i))
        end
      end
      if #conflicts > 0 then
        return conflicts
      end
      for _, key in ipairs(KEYS) do
        redis.call('SET', key, owner, 'EX', ttl)
      end
      return {}
      """;

  private static final String RELEASE_LUA =
      """
      local owner = ARGV[1]
      for _, key in ipairs(KEYS) do
        local current = redis.call('GET', key)
        if current == owner then
          redis.call('DEL', key)
        end
      end
      return 1
      """;

  private final StringRedisTemplate redisTemplate;
  private final DefaultRedisScript<List> acquireScript;
  private final DefaultRedisScript<Long> releaseScript;

  public RedisSeatLockManager(StringRedisTemplate redisTemplate) {
    this.redisTemplate = redisTemplate;
    this.acquireScript = new DefaultRedisScript<>(ACQUIRE_LUA, List.class);
    this.releaseScript = new DefaultRedisScript<>(RELEASE_LUA, Long.class);
  }

  @Override
  @SuppressWarnings("unchecked")
  public SeatLockResult tryAcquireBatch(
      UUID showtimeId, List<UUID> seatIds, UUID userId, String holdToken, Duration ttl) {
    if (seatIds == null || seatIds.isEmpty()) {
      return new SeatLockResult(SeatLockOutcome.BYPASSED, List.of());
    }
    List<UUID> sorted = seatIds.stream().distinct().sorted().toList();
    List<String> keys = sorted.stream().map(id -> keyFor(showtimeId, id)).toList();
    String ownerValue = ownerToken(userId, holdToken);
    long ttlSeconds = Math.max(10L, ttl.toSeconds());

    try {
      List<Object> conflictIndices =
          redisTemplate.execute(acquireScript, keys, ownerValue, String.valueOf(ttlSeconds));
      if (conflictIndices != null && !conflictIndices.isEmpty()) {
        List<UUID> conflicting = new ArrayList<>();
        for (Object idxObj : conflictIndices) {
          int oneBased = Integer.parseInt(String.valueOf(idxObj));
          if (oneBased >= 1 && oneBased <= sorted.size()) {
            conflicting.add(sorted.get(oneBased - 1));
          }
        }
        return new SeatLockResult(SeatLockOutcome.CONTENTION, conflicting);
      }

      registerRollbackCompensation(showtimeId, sorted, userId, holdToken);
      return new SeatLockResult(SeatLockOutcome.ACQUIRED, List.of());
    } catch (DataAccessException | IllegalStateException ex) {
      log.warn(
          "Redis seat fast-gate unavailable; falling back to PostgreSQL guard: {}",
          ex.getMessage());
      return new SeatLockResult(SeatLockOutcome.BYPASSED, List.of());
    }
  }

  @Override
  public void releaseBatch(UUID showtimeId, List<UUID> seatIds, UUID userId, String holdToken) {
    if (seatIds == null || seatIds.isEmpty()) {
      return;
    }
    List<String> keys = seatIds.stream().distinct().map(id -> keyFor(showtimeId, id)).toList();
    try {
      redisTemplate.execute(releaseScript, keys, ownerToken(userId, holdToken));
    } catch (DataAccessException | IllegalStateException ex) {
      log.warn("Failed releasing Redis seat lock keys cleanly: {}", ex.getMessage());
    }
  }

  private void registerRollbackCompensation(
      UUID showtimeId, List<UUID> seatIds, UUID userId, String holdToken) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      return;
    }
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED) {
              releaseBatch(showtimeId, seatIds, userId, holdToken);
            }
          }
        });
  }

  public static String keyFor(UUID showtimeId, UUID seatId) {
    return "seat:lock:" + showtimeId + ":" + seatId;
  }

  private String ownerToken(UUID userId, String holdToken) {
    return userId + ":" + holdToken;
  }
}
