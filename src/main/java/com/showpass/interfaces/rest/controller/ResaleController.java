package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.orders.ResaleUseCase;
import com.showpass.domain.model.OrderModels.ResaleListingView;
import com.showpass.domain.model.OrderModels.TicketView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Capped fan-to-fan resale marketplace endpoints. */
@RestController
public class ResaleController {

  private final ResaleUseCase resaleUseCase;

  public ResaleController(ResaleUseCase resaleUseCase) {
    this.resaleUseCase = resaleUseCase;
  }

  public record CreateResaleListingRequest(
      @NotNull UUID ticketId, @Min(10000) long askingPriceMinorUnits) {}

  @GetMapping("/api/v1/resale/listings")
  public ResponseEntity<List<ResaleListingView>> list(
      @RequestParam(required = false) UUID eventId) {
    return ResponseEntity.ok(resaleUseCase.listActive(eventId));
  }

  @PostMapping("/api/v1/resale/listings")
  public ResponseEntity<ResaleListingView> create(
      @Valid @RequestBody CreateResaleListingRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(resaleUseCase.createListing(request.ticketId(), request.askingPriceMinorUnits()));
  }

  @DeleteMapping("/api/v1/resale/listings/{listingId}")
  public ResponseEntity<Void> cancel(@PathVariable UUID listingId) {
    resaleUseCase.cancelListing(listingId);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/api/v1/resale/listings/{listingId}/purchase")
  public ResponseEntity<TicketView> purchase(
      @PathVariable UUID listingId, @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return ResponseEntity.ok(resaleUseCase.purchaseListing(listingId, idempotencyKey));
  }
}
