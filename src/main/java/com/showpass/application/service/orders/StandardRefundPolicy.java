package com.showpass.application.service.orders;

import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderStatus;
import com.showpass.domain.model.OrderModels.RefundDecision;
import com.showpass.domain.port.RefundPolicy;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

/** Evaluates refund eligibility based on event status and 48-hour showtime cutoff. */
@Service
public class StandardRefundPolicy implements RefundPolicy {

  private static final Duration FAN_CUTOFF = Duration.ofHours(48);

  @Override
  public RefundDecision evaluate(OrderDetail order, String eventStatus, Instant now) {
    if (order.status() != OrderStatus.CONFIRMED) {
      return new RefundDecision(false, 0L, false, "Only confirmed orders can be refunded.");
    }
    if ("CANCELLED".equalsIgnoreCase(eventStatus)) {
      return new RefundDecision(
          true, order.grandTotalMinorUnits(), true, "Full refund due to event cancellation.");
    }
    if ("POSTPONED".equalsIgnoreCase(eventStatus) || "RESCHEDULED".equalsIgnoreCase(eventStatus)) {
      return new RefundDecision(
          true,
          order.grandTotalMinorUnits(),
          true,
          "Full self-service refund due to event schedule change.");
    }
    if (order.showtimeStart().isAfter(now.plus(FAN_CUTOFF))) {
      long processingRetention = Math.min(2500L, order.feesMinorUnits());
      long refundAmount = Math.max(0L, order.grandTotalMinorUnits() - processingRetention);
      return new RefundDecision(
          true,
          refundAmount,
          false,
          "Fan cancellation (>48h before showtime): ticket & service fees refunded.");
    }
    return new RefundDecision(
        false,
        0L,
        false,
        "Self-service refunds close 48 hours before showtime unless the event is cancelled or rescheduled.");
  }
}
