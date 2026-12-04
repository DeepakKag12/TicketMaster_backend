package com.showpass.infrastructure.security;

import com.showpass.domain.model.OrderModels.TicketQrPayload;
import com.showpass.domain.port.TicketQrSigner;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** SafeTix-style rotating HMAC-SHA256 QR signer with 15-second windows and 1-window clock grace. */
@Component
public class HmacTotpQrSigner implements TicketQrSigner {

  public static final long WINDOW_SECONDS = 15L;
  private final SecureRandom secureRandom = new SecureRandom();

  @Override
  public TicketQrPayload generatePayload(
      UUID ticketId, String ticketCode, String qrSecret, Instant now) {
    long window = now.getEpochSecond() / WINDOW_SECONDS;
    long nextBoundary = (window + 1) * WINDOW_SECONDS;
    long ttl = Math.max(1L, nextBoundary - now.getEpochSecond());
    String sig = signWindow(ticketId, qrSecret, window);
    String payload = "SP1." + ticketId + "." + window + "." + sig;
    return new TicketQrPayload(
        ticketId, ticketCode, payload, window, Instant.ofEpochSecond(nextBoundary), ttl);
  }

  @Override
  public boolean verifyPayload(
      String qrPayload, UUID expectedTicketId, String qrSecret, Instant now) {
    if (qrPayload == null || qrSecret == null) {
      return false;
    }
    String[] parts = qrPayload.trim().split("\\.");
    if (parts.length != 4 || !"SP1".equals(parts[0])) {
      return false;
    }
    UUID payloadTicketId;
    long payloadWindow;
    try {
      payloadTicketId = UUID.fromString(parts[1]);
      payloadWindow = Long.parseLong(parts[2]);
    } catch (IllegalArgumentException ex) {
      return false;
    }
    if (!payloadTicketId.equals(expectedTicketId)) {
      return false;
    }
    long currentWindow = now.getEpochSecond() / WINDOW_SECONDS;
    if (payloadWindow > currentWindow || payloadWindow < currentWindow - 1) {
      return false;
    }
    String expectedSig = signWindow(expectedTicketId, qrSecret, payloadWindow);
    return MessageDigest.isEqual(
        expectedSig.getBytes(StandardCharsets.UTF_8), parts[3].getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public String generateSecret() {
    byte[] bytes = new byte[32];
    secureRandom.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static String signWindow(UUID ticketId, String qrSecret, long window) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(qrSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] raw = mac.doFinal((ticketId + ":" + window).getBytes(StandardCharsets.UTF_8));
      String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
      return encoded.substring(0, Math.min(24, encoded.length()));
    } catch (Exception ex) {
      throw new IllegalStateException("Failed to sign ticket QR", ex);
    }
  }
}
