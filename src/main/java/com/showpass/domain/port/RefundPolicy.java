package com.showpass.domain.port;

import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.RefundDecision;
import java.time.Instant;

/** Policy evaluating refund eligibility and amounts for event changes or fan cancellations. */
public interface RefundPolicy {

  RefundDecision evaluate(OrderDetail order, String eventStatus, Instant now);
}
