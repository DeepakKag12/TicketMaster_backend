package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.delivery.GateScannerService;
import com.showpass.domain.model.DeliveryModels.GateManifest;
import com.showpass.domain.model.DeliveryModels.GateVerifyResult;
import com.showpass.domain.model.DeliveryModels.OfflineScanItem;
import com.showpass.domain.model.DeliveryModels.OfflineSyncItemResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Venue gate scanner endpoints for rotating QR verification and offline PWA sync. */
@RestController
@RequestMapping("/api/v1/gate")
@Tag(name = "Gate", description = "Gate QR verification and offline check-in manifest")
public class GateController {

  public record VerifyGateRequest(
      @NotNull UUID showtimeId,
      @NotBlank String qrPayload,
      String clientScanId,
      boolean manualCodeFallback) {}

  public record OfflineSyncRequest(
      @NotNull UUID showtimeId,
      @NotBlank String qrPayload,
      @NotBlank String clientScanId,
      Instant scannedAt) {}

  private final GateScannerService gateService;

  public GateController(GateScannerService gateService) {
    this.gateService = gateService;
  }

  @PostMapping("/verify")
  @Operation(summary = "Verify a rotating QR payload or manual ticket code and atomically check in")
  public ResponseEntity<GateVerifyResult> verify(@Valid @RequestBody VerifyGateRequest req) {
    return ResponseEntity.ok(
        gateService.verifyScan(
            req.showtimeId(), req.qrPayload(), req.clientScanId(), req.manualCodeFallback()));
  }

  @GetMapping("/events/{eventId}/manifest")
  @Operation(summary = "Download signed offline check-in manifest for IndexedDB caching")
  public ResponseEntity<GateManifest> getManifest(@PathVariable UUID eventId) {
    return ResponseEntity.ok(gateService.getOfflineManifest(eventId));
  }

  @PostMapping("/sync")
  @Operation(summary = "Reconcile queued offline gate scans idempotently")
  public ResponseEntity<List<OfflineSyncItemResult>> syncOfflineScans(
      @Valid @RequestBody List<OfflineSyncRequest> scans) {
    List<OfflineScanItem> items =
        scans.stream()
            .map(
                s ->
                    new OfflineScanItem(
                        s.clientScanId(),
                        s.showtimeId(),
                        s.qrPayload(),
                        s.scannedAt() == null ? Instant.now() : s.scannedAt()))
            .toList();
    return ResponseEntity.ok(gateService.syncOfflineScans(items));
  }
}
