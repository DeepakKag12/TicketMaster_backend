package com.showpass.domain.port;

import com.showpass.domain.model.PricingModels.FeeRule;
import java.util.List;
import java.util.UUID;

/** Loads active fee rules for an event (falling back to global schedule). */
public interface FeeSchedulePort {

  List<FeeRule> findActiveRulesForEvent(UUID eventId);
}
