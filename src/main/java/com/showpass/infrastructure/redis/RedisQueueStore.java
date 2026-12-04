package com.showpass.infrastructure.redis;

import com.showpass.domain.model.WaitingRoomModels.QueueConfig;
import com.showpass.domain.model.WaitingRoomModels.QueuePositionSnapshot;
import com.showpass.domain.model.WaitingRoomModels.QueueStatus;
import com.showpass.domain.port.QueueStore;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** Redis ZSET implementation of the virtual waiting room queue store. */
@Component
public class RedisQueueStore implements QueueStore {

  private static final int DEFAULT_BATCH_SIZE = 25;
  private static final int DEFAULT_INTERVAL_SECONDS = 5;
  private static final String ACTIVE_ROOMS_KEY = "queue:active_rooms";

  private static final DefaultRedisScript<Long> ENQUEUE_IF_ABSENT_SCRIPT =
      new DefaultRedisScript<>(
          """
          local existing = redis.call('ZSCORE', KEYS[1], ARGV[1])
          if existing then
            return 0
          end
          local seq = redis.call('INCR', KEYS[2])
          redis.call('ZADD', KEYS[1], seq, ARGV[1])
          redis.call('SADD', KEYS[3], ARGV[2])
          return 1
          """,
          Long.class);

  private final StringRedisTemplate redis;

  public RedisQueueStore(StringRedisTemplate redis) {
    this.redis = redis;
  }

  @Override
  public QueuePositionSnapshot join(UUID showtimeId, UUID userId, boolean highDemand, Instant now) {
    if (!highDemand || isAdmitted(showtimeId, userId)) {
      return getStatus(showtimeId, userId, highDemand);
    }
    redis.execute(
        ENQUEUE_IF_ABSENT_SCRIPT,
        List.of(roomKey(showtimeId), seqKey(showtimeId), ACTIVE_ROOMS_KEY),
        userId.toString(),
        showtimeId.toString());
    return getStatus(showtimeId, userId, true);
  }

  @Override
  public QueuePositionSnapshot getStatus(UUID showtimeId, UUID userId, boolean highDemand) {
    QueueConfig config = getConfig(showtimeId);
    if (!highDemand) {
      return new QueuePositionSnapshot(
          showtimeId,
          QueueStatus.ADMITTED,
          0,
          0,
          0,
          null,
          null,
          config.batchSize(),
          config.intervalSeconds(),
          false);
    }

    if (isAdmitted(showtimeId, userId)) {
      String token = getStoredAdmissionToken(showtimeId, userId).orElse(null);
      Instant expiresAt = admissionExpiry(showtimeId, userId).orElse(null);
      long waiting = waitingCount(showtimeId);
      return new QueuePositionSnapshot(
          showtimeId,
          QueueStatus.ADMITTED,
          0,
          waiting,
          0,
          token,
          expiresAt,
          config.batchSize(),
          config.intervalSeconds(),
          true);
    }

    Long rank = redis.opsForZSet().rank(roomKey(showtimeId), userId.toString());
    long totalWaiting = waitingCount(showtimeId);
    if (rank == null) {
      return new QueuePositionSnapshot(
          showtimeId,
          QueueStatus.NONE,
          0,
          totalWaiting,
          0,
          null,
          null,
          config.batchSize(),
          config.intervalSeconds(),
          true);
    }

    long position = rank + 1;
    long wavesAhead = Math.max(1L, (position + config.batchSize() - 1) / config.batchSize());
    long etaSeconds = wavesAhead * config.intervalSeconds();
    return new QueuePositionSnapshot(
        showtimeId,
        QueueStatus.QUEUED,
        position,
        totalWaiting,
        etaSeconds,
        null,
        null,
        config.batchSize(),
        config.intervalSeconds(),
        true);
  }

  @Override
  public List<UUID> popNextBatch(
      UUID showtimeId, int batchSize, Duration admissionTtl, Instant now) {
    if (batchSize <= 0) {
      return List.of();
    }
    Set<TypedTuple<String>> popped = redis.opsForZSet().popMin(roomKey(showtimeId), batchSize);
    if (popped == null || popped.isEmpty()) {
      redis.opsForSet().remove(ACTIVE_ROOMS_KEY, showtimeId.toString());
      return List.of();
    }
    List<UUID> admitted = new ArrayList<>(popped.size());
    for (TypedTuple<String> tuple : popped) {
      if (tuple.getValue() == null) {
        continue;
      }
      UUID userId = UUID.fromString(tuple.getValue());
      admitted.add(userId);
    }
    if (waitingCount(showtimeId) == 0) {
      redis.opsForSet().remove(ACTIVE_ROOMS_KEY, showtimeId.toString());
    }
    return admitted;
  }

  @Override
  public boolean isAdmitted(UUID showtimeId, UUID userId) {
    Boolean exists = redis.hasKey(admittedKey(showtimeId, userId));
    return Boolean.TRUE.equals(exists);
  }

  @Override
  public Optional<Instant> admissionExpiry(UUID showtimeId, UUID userId) {
    Long ttl = redis.getExpire(admittedKey(showtimeId, userId), TimeUnit.SECONDS);
    if (ttl == null || ttl <= 0) {
      return Optional.empty();
    }
    return Optional.of(Instant.now().plusSeconds(ttl));
  }

  @Override
  public void storeAdmissionToken(
      UUID showtimeId,
      UUID userId,
      String admissionToken,
      Duration admissionTtl,
      Instant expiresAt) {
    redis.opsForValue().set(admittedKey(showtimeId, userId), admissionToken, admissionTtl);
  }

  @Override
  public Optional<String> getStoredAdmissionToken(UUID showtimeId, UUID userId) {
    return Optional.ofNullable(redis.opsForValue().get(admittedKey(showtimeId, userId)));
  }

  @Override
  public void leave(UUID showtimeId, UUID userId) {
    redis.opsForZSet().remove(roomKey(showtimeId), userId.toString());
    if (waitingCount(showtimeId) == 0) {
      redis.opsForSet().remove(ACTIVE_ROOMS_KEY, showtimeId.toString());
    }
  }

  @Override
  public void configureRoom(UUID showtimeId, QueueConfig config) {
    redis
        .opsForHash()
        .putAll(
            configKey(showtimeId),
            Map.of(
                "batchSize", String.valueOf(config.batchSize()),
                "intervalSeconds", String.valueOf(config.intervalSeconds())));
  }

  @Override
  public QueueConfig getConfig(UUID showtimeId) {
    Map<Object, Object> entries = redis.opsForHash().entries(configKey(showtimeId));
    if (entries.isEmpty()) {
      return new QueueConfig(DEFAULT_BATCH_SIZE, DEFAULT_INTERVAL_SECONDS);
    }
    int batchSize = parseInt(entries.get("batchSize"), DEFAULT_BATCH_SIZE);
    int intervalSeconds = parseInt(entries.get("intervalSeconds"), DEFAULT_INTERVAL_SECONDS);
    return new QueueConfig(batchSize, intervalSeconds);
  }

  @Override
  public List<UUID> activeShowtimeIds() {
    Set<String> members = redis.opsForSet().members(ACTIVE_ROOMS_KEY);
    if (members == null || members.isEmpty()) {
      return Collections.emptyList();
    }
    List<UUID> result = new ArrayList<>(members.size());
    for (String id : members) {
      result.add(UUID.fromString(id));
    }
    return result;
  }

  @Override
  public long waitingCount(UUID showtimeId) {
    Long size = redis.opsForZSet().zCard(roomKey(showtimeId));
    return size != null ? size : 0L;
  }

  private static int parseInt(Object raw, int fallback) {
    if (raw == null) {
      return fallback;
    }
    try {
      return Integer.parseInt(raw.toString());
    } catch (NumberFormatException ex) {
      return fallback;
    }
  }

  private static String roomKey(UUID showtimeId) {
    return "queue:room:" + showtimeId;
  }

  private static String seqKey(UUID showtimeId) {
    return "queue:seq:" + showtimeId;
  }

  private static String admittedKey(UUID showtimeId, UUID userId) {
    return "queue:admitted:" + showtimeId + ":" + userId;
  }

  private static String configKey(UUID showtimeId) {
    return "queue:config:" + showtimeId;
  }
}
