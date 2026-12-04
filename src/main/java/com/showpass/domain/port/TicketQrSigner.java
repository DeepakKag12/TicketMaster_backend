package com.showpass.domain.port;

import com.showpass.domain.model.OrderModels.TicketQrPayload;
import java.time.Instant;
import java.util.UUID;

/** SafeTix-style rotating HMAC QR payload generator and verifier. */
public interface TicketQrSigner {

  TicketQrPayload generatePayload(UUID ticketId, String ticketCode, String qrSecret, Instant now);

  boolean verifyPayload(String qrPayload, UUID expectedTicketId, String qrSecret, Instant now);

  String generateSecret();
}
