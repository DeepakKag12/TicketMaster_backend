package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.seatmap.AcquireHoldUseCase;
import com.showpass.application.usecase.seatmap.AcquireHoldUseCase.AcquireHoldInput;
import com.showpass.application.usecase.seatmap.ApplyHoldPromoUseCase;
import com.showpass.application.usecase.seatmap.GetHoldUseCase;
import com.showpass.application.usecase.seatmap.ReleaseHoldUseCase;
import com.showpass.domain.model.SeatHoldModels.HoldView;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionMode;
import com.showpass.infrastructure.ratelimit.RateLimit;
import com.showpass.infrastructure.ratelimit.RateLimitKeyType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Authenticated endpoints for acquiring, inspecting, and releasing TTL seat/GA holds. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Seats", description = "Seat holds and concurrency-safe locking")
public class HoldController {

  public record AcquireHoldRequest(
      @NotNull SeatSelectionMode mode,
      List<UUID> seatIds,
      UUID sectionId,
      @Min(1) Integer quantity,
      String tierType,
      boolean accessibleOnly,
      boolean allowSplit,
      String promoCode,
      String presaleCode) {}

  public record ApplyPromoRequest(@NotBlank String promoCode) {}

  private final AcquireHoldUseCase acquireHoldUseCase;
  private final GetHoldUseCase getHoldUseCase;
  private final ReleaseHoldUseCase releaseHoldUseCase;
  private final ApplyHoldPromoUseCase applyHoldPromoUseCase;

  public HoldController(
      AcquireHoldUseCase acquireHoldUseCase,
      GetHoldUseCase getHoldUseCase,
      ReleaseHoldUseCase releaseHoldUseCase,
      ApplyHoldPromoUseCase applyHoldPromoUseCase) {
    this.acquireHoldUseCase = acquireHoldUseCase;
    this.getHoldUseCase = getHoldUseCase;
    this.releaseHoldUseCase = releaseHoldUseCase;
    this.applyHoldPromoUseCase = applyHoldPromoUseCase;
  }

  @PostMapping("/showtimes/{showtimeId}/holds")
  @RateLimit(
      scope = "hold-acquire",
      limit = 15,
      windowSeconds = 60,
      by = RateLimitKeyType.USER_OR_IP)
  @Operation(summary = "Acquire an atomic TTL hold for manual, best-available, or GA selection")
  public ResponseEntity<HoldView> acquireHold(
      @PathVariable UUID showtimeId,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @RequestHeader(value = "X-Queue-Admission-Token", required = false)
          String queueAdmissionToken,
      @RequestHeader(value = "X-Device-Fingerprint", required = false) String deviceFingerprint,
      @Valid @RequestBody AcquireHoldRequest request) {
    HoldView hold =
        acquireHoldUseCase.execute(
            new AcquireHoldInput(
                showtimeId,
                idempotencyKey,
                request.mode(),
                request.seatIds(),
                request.sectionId(),
                request.quantity(),
                request.tierType(),
                request.accessibleOnly(),
                request.allowSplit(),
                queueAdmissionToken,
                deviceFingerprint,
                request.promoCode(),
                request.presaleCode()));
    return ResponseEntity.status(HttpStatus.CREATED).body(hold);
  }

  @PostMapping("/holds/{holdToken}/promo")
  @RateLimit(scope = "hold-promo", limit = 20, windowSeconds = 60, by = RateLimitKeyType.USER_OR_IP)
  @Operation(summary = "Apply a promo code to an active hold")
  public ResponseEntity<HoldView> applyPromo(
      @PathVariable String holdToken, @Valid @RequestBody ApplyPromoRequest request) {
    return ResponseEntity.ok(applyHoldPromoUseCase.execute(holdToken, request.promoCode()));
  }

  @DeleteMapping("/holds/{holdToken}/promo")
  @Operation(summary = "Remove applied promo code from an active hold")
  public ResponseEntity<HoldView> removePromo(@PathVariable String holdToken) {
    return ResponseEntity.ok(applyHoldPromoUseCase.execute(holdToken, null));
  }

  @GetMapping("/holds/{holdToken}")
  @Operation(summary = "Inspect caller active hold so countdown survives page refresh")
  public ResponseEntity<HoldView> getHold(@PathVariable String holdToken) {
    return ResponseEntity.ok(getHoldUseCase.execute(holdToken));
  }

  @DeleteMapping("/holds/{holdToken}")
  @Operation(summary = "Explicitly release an active hold owned by the caller")
  public ResponseEntity<Void> releaseHold(@PathVariable String holdToken) {
    releaseHoldUseCase.execute(holdToken);
    return ResponseEntity.noContent().build();
  }
}
