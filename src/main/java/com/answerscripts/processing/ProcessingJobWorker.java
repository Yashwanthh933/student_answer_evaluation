package com.answerscripts.processing;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Component
public class ProcessingJobWorker {

    private final ProcessingJobService jobService;
    private final ThreadPoolTaskExecutor executor;
    private final ProcessingSettings settings;

    public ProcessingJobWorker(
            ProcessingJobService jobService,
            @Qualifier("processingJobExecutor") ThreadPoolTaskExecutor executor,
            ProcessingSettings settings) {
        this.jobService = jobService;
        this.executor = executor;
        this.settings = settings;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverOnStartup() {
        jobService.recoverStuckJobs();
    }

    @Scheduled(fixedDelayString = "${app.processing.recovery-interval:1m}")
    public void recoverPeriodically() {
        jobService.recoverStuckJobs();
    }

    @Scheduled(fixedDelayString = "${app.processing.poll-interval:1s}")
    public void poll() {
        int available = settings.concurrency()
                - executor.getActiveCount() - executor.getThreadPoolExecutor().getQueue().size();
        for (int index = 0; index < available; index++) {
            ProcessingJobRepository.ClaimedJob job = jobService.claimNextJob();
            if (job == null) return;
            executor.execute(() -> run(job));
        }
    }

    private void run(ProcessingJobRepository.ClaimedJob job) {
        try {
            if (job.type() == ProcessingJobType.READ) {
                jobService.processReadJob(job);
            } else {
                jobService.processMarkJob(job);
            }
        } catch (RuntimeException exception) {
            jobService.failUnexpectedly(job, exception);
        }
    }
}
