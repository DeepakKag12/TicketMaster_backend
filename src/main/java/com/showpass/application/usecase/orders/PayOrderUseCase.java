package com.showpass.application.usecase.orders;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderStatus;
import com.showpass.domain.model.OrderModels.PaymentStatus;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.OrderStore;
import com.showpass.domain.port.PaymentGateway;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Confirms payment for a pending/failed order while seats are still held. */
@Service
public class PayOrderUseCase {

  private final OrderStore orderStore;
  private final PaymentGateway paymentGateway;
  private final ConfirmOrderUseCase confirmOrderUseCase;
  private final Authorizer authorizer;
  private final Clock clock;

  public PayOrderUseCase(
      OrderStore orderStore,
      PaymentGateway paymentGateway,
      ConfirmOrderUseCase confirmOrderUseCase,
      Authorizer authorizer,
      Clock clock) {
    this.orderStore = orderStore;
    this.paymentGateway = paymentGateway;
    this.confirmOrderUseCase = confirmOrderUseCase;
    this.authorizer = authorizer;
    this.clock = clock;
  }

  @Transactional(noRollbackFor = DomainException.class)
  public OrderDetail execute(UUID orderId, String simulatedOutcome) {
    OrderDetail order =
        orderStore
            .findOrderDetail(orderId)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Order not found."));
    authorizer.requireOwnershipOrAdmin(order.userId());

    if (order.status() == OrderStatus.CONFIRMED) {
      return order;
    }
    if (order.status() != OrderStatus.PAYMENT_PENDING && order.status() != OrderStatus.FAILED) {
      throw new DomainException(
          ErrorCode.CONFLICT, "Order cannot be paid in state " + order.status());
    }

    var result = paymentGateway.confirmIntent(order.paymentIntentId(), simulatedOutcome);
    if (!result.succeeded()) {
      orderStore.updatePaymentStatus(
          order.paymentIntentId(), PaymentStatus.FAILED, 0L, result.failureReason(), clock.now());
      orderStore.transitionOrderStatus(
          order.id(), OrderStatus.PAYMENT_PENDING, OrderStatus.FAILED, clock.now());
      throw new DomainException(
          ErrorCode.PAYMENT_FAILED,
          result.failureReason() != null
              ? result.failureReason()
              : "Payment failed. Please retry.");
    }

    return confirmOrderUseCase.confirmByOrderId(orderId);
  }
}
