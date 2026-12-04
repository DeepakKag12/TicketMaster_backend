package com.showpass.infrastructure.jobs;

import com.showpass.application.usecase.seatmap.ExpireHoldsUseCase;
import org.jobrunr.jobs.annotations.Job;
import org.jobrunr.scheduling.JobScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Registers and executes the recurring JobRunr hold-expiry sweeper every 15 seconds. */
@Component
@ConditionalOnProperty(
    name = "showpass.seed.exit-after-run",
    havingValue = "false",
    matchIfMissing = true)
public class ExpiredHoldCleanupJob {

  private static final Logger log = LoggerFactory.getLogger(ExpiredHoldCleanupJob.class);

  private final ObjectProvider<JobScheduler> jobSchedulerProvider;
  private final ExpireHoldsUseCase expireHoldsUseCase;

  public ExpiredHoldCleanupJob(
      ObjectProvider<JobScheduler> jobSchedulerProvider, ExpireHoldsUseCase expireHoldsUseCase) {
    this.jobSchedulerProvider = jobSchedulerProvider;
    this.expireHoldsUseCase = expireHoldsUseCase;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void registerRecurringJob() {
    jobSchedulerProvider.ifAvailable(
        scheduler ->
            scheduler.scheduleRecurrently(
                "expire-seat-holds", "*/15 * * * * *", this::runExpirySweep));
  }

  @Job(name = "Expire expired ShowPass seat holds", retries = 3)
  public void runExpirySweep() {
    int released = expireHoldsUseCase.execute();
    if (released > 0) {
      log.info("ExpiredHoldCleanupJob released {} expired seat hold(s).", released);
    }
  }
}
