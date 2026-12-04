package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.demand.WaitingRoomService;
import com.showpass.domain.model.WaitingRoomModels.QueuePositionSnapshot;
import com.showpass.infrastructure.ratelimit.RateLimit;
import com.showpass.infrastructure.ratelimit.RateLimitKeyType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Virtual waiting room endpoints for high-demand drops. */
@RestController
public class WaitingRoomController {

  private final WaitingRoomService waitingRoomService;

  public WaitingRoomController(WaitingRoomService waitingRoomService) {
    this.waitingRoomService = waitingRoomService;
  }

  public record QueueStatusResponseDto(
      UUID showtimeId,
      String status,
      long position,
      long totalWaiting,
      long estimatedWaitSeconds,
      String admissionToken,
      Instant admissionExpiresAt,
      int batchSize,
      int intervalSeconds,
      boolean highDemand) {

    static QueueStatusResponseDto from(QueuePositionSnapshot snap) {
      return new QueueStatusResponseDto(
          snap.showtimeId(),
          snap.status().name(),
          snap.position(),
          snap.totalWaiting(),
          snap.estimatedWaitSeconds(),
          snap.admissionToken(),
          snap.admissionExpiresAt(),
          snap.batchSize(),
          snap.intervalSeconds(),
          snap.highDemand());
    }
  }

  public record QueueConfigRequestDto(
      @Min(1) @Max(5000) int batchSize, @Min(1) @Max(300) int intervalSeconds) {}

  @PostMapping("/api/v1/showtimes/{showtimeId}/queue/join")
  @RateLimit(scope = "queue-join", limit = 20, windowSeconds = 60, by = RateLimitKeyType.USER_OR_IP)
  public ResponseEntity<QueueStatusResponseDto> join(@PathVariable UUID showtimeId) {
    return ResponseEntity.ok(QueueStatusResponseDto.from(waitingRoomService.join(showtimeId)));
  }

  @GetMapping("/api/v1/showtimes/{showtimeId}/queue/status")
  @RateLimit(
      scope = "queue-status",
      limit = 60,
      windowSeconds = 60,
      by = RateLimitKeyType.USER_OR_IP)
  public ResponseEntity<QueueStatusResponseDto> status(@PathVariable UUID showtimeId) {
    return ResponseEntity.ok(QueueStatusResponseDto.from(waitingRoomService.getStatus(showtimeId)));
  }

  @DeleteMapping("/api/v1/showtimes/{showtimeId}/queue/leave")
  public ResponseEntity<Void> leave(@PathVariable UUID showtimeId) {
    waitingRoomService.leave(showtimeId);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/api/v1/showtimes/{showtimeId}/queue/dev-admit")
  public ResponseEntity<QueueStatusResponseDto> devAdmit(
      @PathVariable UUID showtimeId, @RequestParam(defaultValue = "10") int count) {
    return ResponseEntity.ok(
        QueueStatusResponseDto.from(waitingRoomService.devAdmit(showtimeId, count)));
  }

  @PutMapping("/api/v1/organizer/showtimes/{showtimeId}/queue-config")
  public ResponseEntity<Void> configure(
      @PathVariable UUID showtimeId, @Valid @RequestBody QueueConfigRequestDto request) {
    waitingRoomService.configureRoom(showtimeId, request.batchSize(), request.intervalSeconds());
    return ResponseEntity.noContent().build();
  }
}
