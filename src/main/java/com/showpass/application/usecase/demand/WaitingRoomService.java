package com.showpass.application.usecase.demand;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.Role;
import com.showpass.domain.model.SeatHoldModels.ShowtimeSalePolicy;
import com.showpass.domain.model.WaitingRoomModels.QueueConfig;
import com.showpass.domain.model.WaitingRoomModels.QueuePositionSnapshot;
import com.showpass.domain.port.AdmissionPolicy;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.QueueRealtimePublisher;
import com.showpass.domain.port.QueueStore;
import com.showpass.domain.port.QueueTokenSigner;
import com.showpass.domain.port.SeatInventory;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Virtual waiting room orchestration for high-demand showtimes. */
@Service
public class WaitingRoomService {

  private static final Duration ADMISSION_TTL = Duration.ofMinutes(10);

  private final QueueStore queueStore;
  private final AdmissionPolicy admissionPolicy;
  private final QueueTokenSigner tokenSigner;
  private final QueueRealtimePublisher realtimePublisher;
  private final SeatInventory seatInventory;
  private final Authorizer authorizer;
  private final Clock clock;

  public WaitingRoomService(
      QueueStore queueStore,
      AdmissionPolicy admissionPolicy,
      QueueTokenSigner tokenSigner,
      QueueRealtimePublisher realtimePublisher,
      SeatInventory seatInventory,
      Authorizer authorizer,
      Clock clock) {
    this.queueStore = queueStore;
    this.admissionPolicy = admissionPolicy;
    this.tokenSigner = tokenSigner;
    this.realtimePublisher = realtimePublisher;
    this.seatInventory = seatInventory;
    this.authorizer = authorizer;
    this.clock = clock;
  }

  public QueuePositionSnapshot join(UUID showtimeId) {
    UUID userId = authorizer.requireCurrentUserId();
    ShowtimeSalePolicy policy = requirePolicy(showtimeId);
    return queueStore.join(showtimeId, userId, policy.highDemand(), clock.now());
  }

  public QueuePositionSnapshot getStatus(UUID showtimeId) {
    UUID userId = authorizer.requireCurrentUserId();
    ShowtimeSalePolicy policy = requirePolicy(showtimeId);
    return queueStore.getStatus(showtimeId, userId, policy.highDemand());
  }

  public void leave(UUID showtimeId) {
    UUID userId = authorizer.requireCurrentUserId();
    queueStore.leave(showtimeId, userId);
  }

  public QueuePositionSnapshot devAdmit(UUID showtimeId, int count) {
    UUID userId = authorizer.requireCurrentUserId();
    ShowtimeSalePolicy policy = requirePolicy(showtimeId);
    if (policy.highDemand()) {
      int safeCount = Math.max(1, Math.min(count, 500));
      admitBatchForShowtime(showtimeId, safeCount);
    }
    return queueStore.getStatus(showtimeId, userId, policy.highDemand());
  }

  public void configureRoom(UUID showtimeId, int batchSize, int intervalSeconds) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    requirePolicy(showtimeId);
    queueStore.configureRoom(showtimeId, new QueueConfig(batchSize, intervalSeconds));
  }

  public void admitActiveRooms() {
    for (UUID showtimeId : queueStore.activeShowtimeIds()) {
      QueueConfig config = queueStore.getConfig(showtimeId);
      long waiting = queueStore.waitingCount(showtimeId);
      int batch = admissionPolicy.computeBatchSize(showtimeId, waiting, config.batchSize());
      if (batch > 0) {
        admitBatchForShowtime(showtimeId, batch);
      }
    }
  }

  public int admitBatchForShowtime(UUID showtimeId, int batchSize) {
    Instant now = clock.now();
    List<UUID> admittedUsers = queueStore.popNextBatch(showtimeId, batchSize, ADMISSION_TTL, now);
    if (admittedUsers.isEmpty()) {
      return 0;
    }
    Instant expiresAt = now.plus(ADMISSION_TTL);
    for (UUID admittedUserId : admittedUsers) {
      String token = tokenSigner.issueAdmissionToken(showtimeId, admittedUserId, expiresAt);
      queueStore.storeAdmissionToken(showtimeId, admittedUserId, token, ADMISSION_TTL, expiresAt);
      realtimePublisher.publishUserAdmitted(showtimeId, admittedUserId, token, expiresAt);
    }
    long remainingWaiting = queueStore.waitingCount(showtimeId);
    realtimePublisher.publishBatchUpdate(showtimeId, remainingWaiting, admittedUsers.size(), now);
    return admittedUsers.size();
  }

  /**
   * Enforces queue admission for high-demand showtimes before seat holds are acquired.
   * Non-high-demand showtimes pass immediately.
   */
  public void verifyAdmissionIfRequired(
      ShowtimeSalePolicy policy, UUID userId, String admissionTokenHeader) {
    if (!policy.highDemand()) {
      return;
    }
    Instant now = clock.now();
    boolean hasValidToken =
        tokenSigner
            .verifyAdmissionToken(admissionTokenHeader, policy.showtimeId(), userId, now)
            .isPresent();
    if (hasValidToken && queueStore.isAdmitted(policy.showtimeId(), userId)) {
      return;
    }
    if (queueStore.isAdmitted(policy.showtimeId(), userId)
        && admissionTokenHeader != null
        && !admissionTokenHeader.isBlank()) {
      // Token may match stored token even if clock skew occurred
      if (queueStore
          .getStoredAdmissionToken(policy.showtimeId(), userId)
          .map(t -> t.equals(admissionTokenHeader.trim()))
          .orElse(false)) {
        return;
      }
    }
    throw new DomainException(
        ErrorCode.QUEUE_ADMISSION_REQUIRED,
        "This high-demand showtime requires an active waiting-room admission pass.");
  }

  private ShowtimeSalePolicy requirePolicy(UUID showtimeId) {
    return seatInventory
        .findShowtimePolicy(showtimeId)
        .orElseThrow(
            () ->
                new DomainException(
                    ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found: " + showtimeId));
  }
}
