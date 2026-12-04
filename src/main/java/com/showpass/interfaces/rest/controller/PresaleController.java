package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.delivery.PresaleService;
import com.showpass.domain.model.DeliveryModels.EventSaleStatus;
import com.showpass.domain.model.DeliveryModels.PresaleValidationResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public & authenticated presale / on-sale stage endpoints. */
@RestController
@RequestMapping("/api/v1/events/{eventId}")
@Tag(name = "Presale", description = "Event on-sale countdown and presale code validation")
public class PresaleController {

  public record ValidatePresaleRequest(@NotBlank String code) {}

  private final PresaleService presaleService;

  public PresaleController(PresaleService presaleService) {
    this.presaleService = presaleService;
  }

  @GetMapping("/sale-status")
  @Operation(summary = "Get current sale window state and active presale metadata")
  public ResponseEntity<EventSaleStatus> getSaleStatus(@PathVariable UUID eventId) {
    return ResponseEntity.ok(presaleService.getSaleStatus(eventId));
  }

  @PostMapping("/presale/validate")
  @Operation(summary = "Validate a presale access code for an event")
  public ResponseEntity<PresaleValidationResult> validateCode(
      @PathVariable UUID eventId, @Valid @RequestBody ValidatePresaleRequest req) {
    return ResponseEntity.ok(presaleService.validateCode(eventId, req.code()));
  }
}
