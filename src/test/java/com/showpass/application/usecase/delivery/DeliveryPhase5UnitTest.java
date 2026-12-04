package com.showpass.application.usecase.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.DeliveryModels.GateVerifyResult;
import com.showpass.domain.model.Role;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.GateStore;
import com.showpass.domain.port.GateStore.TicketLookup;
import com.showpass.domain.port.TicketQrSigner;
import com.showpass.infrastructure.storage.LocalImageStorageAdapter;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DeliveryPhase5UnitTest {

  @TempDir Path tempDir;

  @Test
  void localImageStorageStoresAndLoadsPngAndRejectsTraversal() {
    LocalImageStorageAdapter storage = new LocalImageStorageAdapter(tempDir.toString());
    byte[] fakePng = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47};
    String url = storage.storePoster("poster.png", "image/png", fakePng);

    assertThat(url).startsWith("/api/v1/assets/posters/").endsWith(".png");
    String filename = url.substring(url.lastIndexOf('/') + 1);
    assertThat(storage.loadPoster(filename))
        .isPresent()
        .get()
        .satisfies(
            img -> {
              assertThat(img.contentType()).isEqualTo("image/png");
              assertThat(img.bytes()).isEqualTo(fakePng);
            });

    assertThat(storage.loadPoster("../secret.txt")).isEmpty();
    assertThatThrownBy(() -> storage.storePoster("bad.exe", "application/octet-stream", fakePng))
        .isInstanceOf(DomainException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.VALIDATION_ERROR);
  }

  @Test
  void gateScannerRejectsUnassignedStaffAndVerifiesValidQr() {
    Authorizer authorizer = mock(Authorizer.class);
    GateStore gateStore = mock(GateStore.class);
    TicketQrSigner qrSigner = mock(TicketQrSigner.class);
    Clock clock = () -> Instant.ofEpochSecond(1_700_000_000L);
    AuditLogger auditLogger = mock(AuditLogger.class);

    GateScannerService service =
        new GateScannerService(
            authorizer, gateStore, qrSigner, clock, auditLogger, "test-manifest-secret");

    UUID scannerId = UUID.randomUUID();
    UUID eventId = UUID.randomUUID();
    UUID showtimeId = UUID.randomUUID();
    UUID ticketId = UUID.randomUUID();
    when(authorizer.requireCurrentUserId()).thenReturn(scannerId);
    when(authorizer.hasRole(Role.ADMIN)).thenReturn(false);

    TicketLookup lookup =
        new TicketLookup(
            ticketId,
            eventId,
            showtimeId,
            "SP-TEST01",
            "secret123",
            "VIP",
            "A",
            "1",
            "Aarav Sharma",
            "ACTIVE",
            null);
    when(gateStore.findTicketById(ticketId)).thenReturn(Optional.of(lookup));
    when(gateStore.hasGateAccess(eventId, scannerId, false)).thenReturn(false);

    String qr = "SP1." + ticketId + ".113333333.sig";
    assertThatThrownBy(() -> service.verifyScan(showtimeId, qr, "scan-1", false))
        .isInstanceOf(DomainException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.FORBIDDEN);

    when(gateStore.hasGateAccess(eventId, scannerId, false)).thenReturn(true);
    when(qrSigner.verifyPayload(eq(qr), eq(ticketId), eq("secret123"), any())).thenReturn(true);
    when(gateStore.atomicCheckIn(
            eq(showtimeId),
            eq(ticketId),
            eq(scannerId),
            eq("scan-1"),
            any(),
            eq(true),
            anyBoolean()))
        .thenReturn(
            new GateVerifyResult(
                "VALID",
                ticketId,
                "SP-TEST01",
                "VIP",
                "A",
                "1",
                "Aarav Sharma",
                Instant.now(),
                "Welcome! Entry approved."));

    GateVerifyResult result = service.verifyScan(showtimeId, qr, "scan-1", false);
    assertThat(result.status()).isEqualTo("VALID");
    verify(auditLogger)
        .log(eq(scannerId), eq("GATE_CHECK_IN_VALID"), eq("TICKET"), eq(ticketId), any(), any());
  }
}
