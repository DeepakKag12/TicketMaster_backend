package com.showpass.application.usecase.seatmap.strategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.SeatTakenException;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldAcquisitionPlan;
import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.ReservedSeatCandidate;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionCommand;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionMode;
import com.showpass.domain.model.SeatType;
import com.showpass.domain.port.SeatInventory;
import com.showpass.domain.port.SeatInventory.GaReservationResult;
import com.showpass.domain.port.SeatLockManager;
import com.showpass.domain.port.SeatLockManager.SeatLockOutcome;
import com.showpass.domain.port.SeatLockManager.SeatLockResult;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SeatSelectionStrategiesTest {

  private SeatInventory seatInventory;
  private SeatLockManager seatLockManager;
  private ManualSelectionStrategy manualStrategy;
  private BestAvailableStrategy bestAvailableStrategy;
  private GeneralAdmissionStrategy gaStrategy;

  private final UUID showtimeId = UUID.randomUUID();
  private final UUID eventId = UUID.randomUUID();
  private final UUID userId = UUID.randomUUID();
  private final Instant now = Instant.parse("2026-12-04T10:00:00Z");
  private final Instant expiresAt = now.plusSeconds(600);

  @BeforeEach
  void setUp() {
    seatInventory = mock(SeatInventory.class);
    seatLockManager = mock(SeatLockManager.class);
    manualStrategy = new ManualSelectionStrategy(seatLockManager, seatInventory);
    bestAvailableStrategy = new BestAvailableStrategy(seatInventory, seatLockManager);
    gaStrategy = new GeneralAdmissionStrategy(seatInventory);
  }

  @Test
  void manualStrategyCompensatesRedisWhenPostgresReportsPartialConflict() {
    UUID s1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    UUID s2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
    UUID secId = UUID.randomUUID();

    when(seatLockManager.tryAcquireBatch(eq(showtimeId), any(), eq(userId), eq("h1"), any()))
        .thenReturn(new SeatLockResult(SeatLockOutcome.ACQUIRED, List.of()));
    // Only 1 of 2 rows locked in Postgres -> conflict
    when(seatInventory.lockManualSeats(eq(showtimeId), any(), eq(userId), eq(now), eq(expiresAt)))
        .thenReturn(
            List.of(
                new HeldItemView(
                    UUID.randomUUID(), s1, secId, "Gold", "A", "1", 1, 250000, "INR")));
    when(seatInventory.findUnavailableSeatIds(eq(showtimeId), any(), eq(now)))
        .thenReturn(List.of(s2));
    when(seatInventory.findSuggestedAlternatives(eq(showtimeId), any(), anyInt(), eq(now)))
        .thenReturn(List.of());

    SeatSelectionCommand cmd =
        new SeatSelectionCommand(
            showtimeId,
            eventId,
            userId,
            "h1",
            now,
            expiresAt,
            SeatSelectionMode.MANUAL,
            List.of(s1, s2),
            null,
            null,
            null,
            false,
            false);

    assertThatThrownBy(() -> manualStrategy.selectAndLock(cmd))
        .isInstanceOf(SeatTakenException.class)
        .satisfies(
            ex -> {
              SeatTakenException ste = (SeatTakenException) ex;
              assertThat(ste.errorCode()).isEqualTo(ErrorCode.SEAT_TAKEN);
              assertThat(ste.unavailableSeatIds()).containsExactly(s2);
            });

    verify(seatLockManager).releaseBatch(showtimeId, List.of(s1, s2), userId, "h1");
  }

  @Test
  void bestAvailablePrefersFrontCenterContiguousSeatsAndNeverCrossesAisleGap() {
    UUID secId = UUID.randomUUID();
    // Row A has seats at x=5, x=6 (aisle gap at x=7), x=8, x=9 -> asking for 3 seats cannot span
    // 6->8!
    // Row B has contiguous seats x=3,4,5,6 -> should select Row B [4,5,6] near center or [3,4,5]
    List<ReservedSeatCandidate> candidates =
        List.of(
            candidate(secId, 1, "A", "5", 5, 1),
            candidate(secId, 1, "A", "6", 6, 1),
            candidate(secId, 1, "A", "8", 8, 1),
            candidate(secId, 1, "B", "2", 2, 2),
            candidate(secId, 1, "B", "3", 3, 2),
            candidate(secId, 1, "B", "4", 4, 2),
            candidate(secId, 1, "B", "5", 5, 2));

    when(seatInventory.lockBestAvailableCandidates(eq(showtimeId), eq(null), eq(false), eq(now)))
        .thenReturn(candidates);

    SeatSelectionCommand cmd =
        new SeatSelectionCommand(
            showtimeId,
            eventId,
            userId,
            "h2",
            now,
            expiresAt,
            SeatSelectionMode.BEST_AVAILABLE,
            null,
            null,
            3,
            null,
            false,
            false);

    HoldAcquisitionPlan plan = bestAvailableStrategy.selectAndLock(cmd);
    assertThat(plan.splitWarning()).isFalse();
    assertThat(plan.items()).hasSize(3);
    assertThat(plan.items()).extracting(HeldItemView::rowLabel).containsOnly("B");
    assertThat(plan.items()).extracting(HeldItemView::seatNumber).containsExactly("2", "3", "4");
  }

  @Test
  void bestAvailableSplitFallbackRespectsAllowSplitFlag() {
    UUID secId = UUID.randomUUID();
    // Non-adjacent isolated seats on opposite sides of an aisle
    List<ReservedSeatCandidate> splitOnly =
        List.of(candidate(secId, 1, "A", "1", 1, 1), candidate(secId, 1, "A", "9", 9, 1));

    when(seatInventory.lockBestAvailableCandidates(eq(showtimeId), any(), anyBoolean(), eq(now)))
        .thenReturn(splitOnly);

    SeatSelectionCommand disallowCmd =
        new SeatSelectionCommand(
            showtimeId,
            eventId,
            userId,
            "h3",
            now,
            expiresAt,
            SeatSelectionMode.BEST_AVAILABLE,
            null,
            null,
            2,
            null,
            false,
            false);

    assertThatThrownBy(() -> bestAvailableStrategy.selectAndLock(disallowCmd))
        .isInstanceOf(SeatTakenException.class)
        .satisfies(
            ex ->
                assertThat(((SeatTakenException) ex).errorCode())
                    .isEqualTo(ErrorCode.NO_CONTIGUOUS_SEATS));

    SeatSelectionCommand allowCmd =
        new SeatSelectionCommand(
            showtimeId,
            eventId,
            userId,
            "h4",
            now,
            expiresAt,
            SeatSelectionMode.BEST_AVAILABLE,
            null,
            null,
            2,
            null,
            false,
            true);

    HoldAcquisitionPlan plan = bestAvailableStrategy.selectAndLock(allowCmd);
    assertThat(plan.splitWarning()).isTrue();
    assertThat(plan.items()).hasSize(2);
  }

  @Test
  void generalAdmissionStrategyRecordsRemainingCount() {
    UUID gaSec = UUID.randomUUID();
    HeldItemView item =
        new HeldItemView(null, null, gaSec, "Standing Pit", null, null, 3, 249900, "INR");
    when(seatInventory.reserveGeneralAdmission(showtimeId, gaSec, 3))
        .thenReturn(new GaReservationResult(item, 47));

    SeatSelectionCommand cmd =
        new SeatSelectionCommand(
            showtimeId,
            eventId,
            userId,
            "h5",
            now,
            expiresAt,
            SeatSelectionMode.GENERAL_ADMISSION,
            null,
            gaSec,
            3,
            null,
            false,
            false);

    HoldAcquisitionPlan plan = gaStrategy.selectAndLock(cmd);
    assertThat(plan.outboxType()).isEqualTo(OutboxEventType.GA_UPDATED);
    assertThat(plan.gaRemaining()).isEqualTo(47);
  }

  private ReservedSeatCandidate candidate(
      UUID secId, int tierOrder, String row, String num, int gridX, int gridY) {
    return new ReservedSeatCandidate(
        UUID.randomUUID(),
        UUID.randomUUID(),
        secId,
        "VIP",
        "VIP",
        tierOrder,
        row,
        num,
        SeatType.VIP,
        gridX,
        gridY,
        499900,
        "INR");
  }
}
