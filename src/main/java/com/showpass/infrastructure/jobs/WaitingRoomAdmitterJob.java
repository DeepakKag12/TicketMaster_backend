package com.showpass.infrastructure.jobs;

import com.showpass.application.usecase.demand.WaitingRoomService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodically admits waiting-room batches from Redis ZSETs and broadcasts STOMP updates. */
@Component
@ConditionalOnProperty(
    name = "showpass.seed.exit-after-run",
    havingValue = "false",
    matchIfMissing = true)
public class WaitingRoomAdmitterJob {

  private final WaitingRoomService waitingRoomService;

  public WaitingRoomAdmitterJob(WaitingRoomService waitingRoomService) {
    this.waitingRoomService = waitingRoomService;
  }

  @Scheduled(fixedDelay = 3000)
  public void admitNextWaves() {
    waitingRoomService.admitActiveRooms();
  }
}
