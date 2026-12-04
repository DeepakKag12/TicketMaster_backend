package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.orders.ConfirmOrderUseCase;
import com.showpass.application.usecase.orders.CreateOrderUseCase;
import com.showpass.application.usecase.orders.CreateOrderUseCase.CreateOrderInput;
import com.showpass.application.usecase.orders.PayOrderUseCase;
import com.showpass.application.usecase.orders.RefundOrderUseCase;
import com.showpass.application.usecase.orders.UpdateEventStatusUseCase;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.EventStatus;
import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderSummary;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.OrderStore;
import com.showpass.domain.port.PaymentGateway;
import com.showpass.infrastructure.ratelimit.RateLimit;
import com.showpass.infrastructure.ratelimit.RateLimitKeyType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Checkout, payment confirmation, webhook, refund, and event-status endpoints. */
@RestController
public class OrderController {

  private final CreateOrderUseCase createOrderUseCase;
  private final PayOrderUseCase payOrderUseCase;
  private final ConfirmOrderUseCase confirmOrderUseCase;
  private final RefundOrderUseCase refundOrderUseCase;
  private final UpdateEventStatusUseCase updateEventStatusUseCase;
  private final OrderStore orderStore;
  private final PaymentGateway paymentGateway;
  private final Authorizer authorizer;

  public OrderController(
      CreateOrderUseCase createOrderUseCase,
      PayOrderUseCase payOrderUseCase,
      ConfirmOrderUseCase confirmOrderUseCase,
      RefundOrderUseCase refundOrderUseCase,
      UpdateEventStatusUseCase updateEventStatusUseCase,
      OrderStore orderStore,
      PaymentGateway paymentGateway,
      Authorizer authorizer) {
    this.createOrderUseCase = createOrderUseCase;
    this.payOrderUseCase = payOrderUseCase;
    this.confirmOrderUseCase = confirmOrderUseCase;
    this.refundOrderUseCase = refundOrderUseCase;
    this.updateEventStatusUseCase = updateEventStatusUseCase;
    this.orderStore = orderStore;
    this.paymentGateway = paymentGateway;
    this.authorizer = authorizer;
  }

  public record CreateOrderRequest(
      @NotBlank String holdToken,
      @NotBlank @Email String contactEmail,
      @NotBlank String contactPhone,
      boolean acceptTerms) {}

  public record PayOrderRequest(String paymentMethod, String simulatedOutcome) {}

  public record UpdateEventStatusRequest(@NotNull EventStatus status, String reason) {}

  @PostMapping("/api/v1/orders")
  @RateLimit(
      scope = "order-create",
      limit = 15,
      windowSeconds = 60,
      by = RateLimitKeyType.USER_OR_IP)
  public ResponseEntity<OrderDetail> createOrder(
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateOrderRequest request) {
    OrderDetail created =
        createOrderUseCase.execute(
            new CreateOrderInput(
                idempotencyKey,
                request.holdToken(),
                request.contactEmail(),
                request.contactPhone(),
                request.acceptTerms()));
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
  }

  @GetMapping("/api/v1/orders")
  public ResponseEntity<List<OrderSummary>> listMyOrders() {
    UUID userId = authorizer.requireCurrentUserId();
    return ResponseEntity.ok(orderStore.findOrdersForUser(userId));
  }

  @GetMapping("/api/v1/orders/{orderId}")
  public ResponseEntity<OrderDetail> getOrder(@PathVariable UUID orderId) {
    OrderDetail order =
        orderStore
            .findOrderDetail(orderId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Order not found."));
    authorizer.requireOwnershipOrAdmin(order.userId());
    return ResponseEntity.ok(order);
  }

  @PostMapping("/api/v1/orders/{orderId}/pay")
  @RateLimit(scope = "order-pay", limit = 20, windowSeconds = 60, by = RateLimitKeyType.USER_OR_IP)
  public ResponseEntity<OrderDetail> payOrder(
      @PathVariable UUID orderId, @RequestBody(required = false) PayOrderRequest request) {
    String outcome = request != null ? request.simulatedOutcome() : "SUCCEEDED";
    return ResponseEntity.ok(payOrderUseCase.execute(orderId, outcome));
  }

  @PostMapping("/api/v1/orders/{orderId}/refund")
  public ResponseEntity<OrderDetail> refundOrder(@PathVariable UUID orderId) {
    return ResponseEntity.ok(refundOrderUseCase.refundForFan(orderId));
  }

  @PostMapping("/api/v1/webhooks/payments")
  public ResponseEntity<Void> handleWebhook(
      @RequestBody String payload,
      @RequestHeader(value = "Stripe-Signature", required = false) String stripeSig,
      @RequestHeader(value = "X-Mock-Signature", required = false) String mockSig) {
    String sig = stripeSig != null ? stripeSig : mockSig;
    var eventOpt = paymentGateway.verifyAndParseWebhook(payload, sig);
    if (eventOpt.isEmpty()) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    }
    var event = eventOpt.get();
    if (!orderStore.recordWebhookEventIfNew(event.providerEventId(), event.eventType())) {
      return ResponseEntity.ok().build();
    }
    if ("payment_intent.succeeded".equals(event.eventType())) {
      orderStore
          .findOrderByPaymentIntentId(event.providerIntentId())
          .ifPresent(order -> confirmOrderUseCase.confirmByOrderId(order.id()));
    } else if ("payment_intent.payment_failed".equals(event.eventType())) {
      confirmOrderUseCase.markPaymentFailed(event.providerIntentId(), event.failureReason());
    }
    return ResponseEntity.ok().build();
  }

  @PatchMapping("/api/v1/organizer/events/{eventId}/status")
  public ResponseEntity<Void> updateEventStatus(
      @PathVariable UUID eventId, @Valid @RequestBody UpdateEventStatusRequest request) {
    updateEventStatusUseCase.execute(eventId, request.status());
    return ResponseEntity.noContent().build();
  }
}
