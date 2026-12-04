package com.showpass.infrastructure.config;

import com.showpass.domain.model.SeatHoldModels.TicketingPolicySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Exposes typed domain ticketing policy settings and enables scheduled outbox dispatch. */
@Configuration
@EnableScheduling
public class TicketingPolicyConfig {

  @Bean
  public TicketingPolicySettings ticketingPolicySettings(ShowPassProperties properties) {
    return new TicketingPolicySettings(
        properties.ticketing().seatLockTtlSeconds(),
        properties.ticketing().maxSeatsPerOrder(),
        properties.ticketing().maxTicketsPerUserPerEvent());
  }
}
