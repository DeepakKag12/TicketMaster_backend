package com.showpass.infrastructure.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Typed and validated configuration properties mapped from environment variables. */
@Validated
@ConfigurationProperties(prefix = "showpass")
public record ShowPassProperties(
    @Valid @NotNull AppProperties app,
    @Valid @NotNull SecurityProperties security,
    @Valid @NotNull TicketingProperties ticketing,
    @Valid @NotNull PaymentProperties payments,
    @Valid @NotNull EmailProperties email,
    @Valid @NotNull IntegrationsProperties integrations) {

  public record AppProperties(
      @NotBlank String frontendBaseUrl,
      @NotBlank String apiBaseUrl,
      @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency) {}

  public record SecurityProperties(
      @NotBlank String jwtAccessSecret,
      @NotBlank String jwtRefreshSecret,
      @Min(60000) long jwtAccessExpiryMs,
      @Min(60000) long jwtRefreshExpiryMs,
      @NotBlank String cookieDomain,
      String googleClientId,
      String googleClientSecret,
      String googleCallbackUrl) {}

  public record TicketingProperties(
      @Min(30) int seatLockTtlSeconds,
      @Min(1) @Max(20) int maxSeatsPerOrder,
      @Min(1) @Max(50) int maxTicketsPerUserPerEvent,
      @NotBlank String ticketQrHmacSecret,
      @Min(5) int qrTokenTtlSeconds,
      @Min(1) int transferExpiryHours,
      @Min(100) @Max(300) int resaleMaxPricePercent,
      @Min(0) @Max(50) int serviceFeePercent,
      @Min(0) int facilityChargeFlat,
      @Min(0) int orderProcessingFeeFlat,
      @Min(0) @Max(50) int gstPercent,
      @Min(1) int waitingRoomAdmitPerInterval,
      @Min(1) int waitingRoomIntervalSeconds,
      @Min(1) int waitingRoomPurchaseWindowMinutes,
      @Min(1) int rateLimitWindowSeconds,
      @Min(1) int rateLimitMaxRequests) {}

  public record PaymentProperties(
      @NotBlank @Pattern(regexp = "^(MOCK|STRIPE)$") String provider,
      String stripeApiKey,
      String stripeWebhookSecret) {}

  public record EmailProperties(
      @NotBlank @Pattern(regexp = "^(console|mailpit|smtp)$") String provider,
      @NotBlank @Email String fromAddress,
      @NotBlank String host,
      @Min(1) @Max(65535) int port,
      String username,
      String password) {}

  public record IntegrationsProperties(
      String ticketmasterApiKey,
      @NotBlank @Pattern(regexp = "^(local|cloudinary)$") String imageStorage,
      String cloudinaryUrl,
      @NotBlank String demoPassword) {}
}
