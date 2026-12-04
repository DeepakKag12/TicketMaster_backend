package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.demand.QuotePriceUseCase;
import com.showpass.application.usecase.demand.QuotePriceUseCase.QuoteCommand;
import com.showpass.domain.model.PricingModels.PriceQuote;
import com.showpass.infrastructure.ratelimit.RateLimit;
import com.showpass.infrastructure.ratelimit.RateLimitKeyType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Pricing quote and promo validation endpoint. */
@RestController
public class PricingController {

  private final QuotePriceUseCase quotePriceUseCase;

  public PricingController(QuotePriceUseCase quotePriceUseCase) {
    this.quotePriceUseCase = quotePriceUseCase;
  }

  public record PriceQuoteRequestDto(
      @NotNull UUID showtimeId,
      String holdToken,
      List<UUID> seatIds,
      UUID sectionId,
      Integer quantity,
      String promoCode) {}

  public record PriceQuoteLineDto(String code, String label, String kind, long amountMinorUnits) {}

  public record PriceQuoteResponseDto(
      String currency,
      int ticketCount,
      long baseSubtotalMinorUnits,
      long dynamicAdjustmentMinorUnits,
      long adjustedSubtotalMinorUnits,
      long discountMinorUnits,
      String promoCode,
      String promoDescription,
      long totalFeesMinorUnits,
      long taxMinorUnits,
      long grandTotalMinorUnits,
      boolean surgeApplied,
      double surgeMultiplier,
      List<PriceQuoteLineDto> lines) {

    public static PriceQuoteResponseDto from(PriceQuote quote) {
      if (quote == null) {
        return null;
      }
      return new PriceQuoteResponseDto(
          quote.currency(),
          quote.ticketCount(),
          quote.baseSubtotalMinorUnits(),
          quote.dynamicAdjustmentMinorUnits(),
          quote.adjustedSubtotalMinorUnits(),
          quote.discountMinorUnits(),
          quote.promoCode(),
          quote.promoDescription(),
          quote.totalFeesMinorUnits(),
          quote.taxMinorUnits(),
          quote.grandTotalMinorUnits(),
          quote.surgeApplied(),
          quote.surgeMultiplier(),
          quote.lines().stream()
              .map(
                  l ->
                      new PriceQuoteLineDto(
                          l.code(), l.label(), l.kind().name(), l.amountMinorUnits()))
              .toList());
    }
  }

  @PostMapping("/api/v1/pricing/quote")
  @RateLimit(
      scope = "pricing-quote",
      limit = 40,
      windowSeconds = 60,
      by = RateLimitKeyType.USER_OR_IP)
  public ResponseEntity<PriceQuoteResponseDto> quote(
      @Valid @RequestBody PriceQuoteRequestDto request) {
    PriceQuote quote =
        quotePriceUseCase.quote(
            new QuoteCommand(
                request.showtimeId(),
                request.holdToken(),
                request.seatIds(),
                request.sectionId(),
                request.quantity(),
                request.promoCode()));
    return ResponseEntity.ok(PriceQuoteResponseDto.from(quote));
  }
}
