package com.answerscripts.processing;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties("app.processing")
public record ProcessingSettings(
        @DefaultValue("1s") Duration pollInterval,
        @DefaultValue("2") int concurrency,
        @DefaultValue("18MB") DataSize maxImageSize,
        @DefaultValue("3") int maximumAttempts,
        @DefaultValue("1m") Duration firstRetryDelay,
        @DefaultValue("5m") Duration secondRetryDelay,
        @DefaultValue("15m") Duration stuckRunningLimit,
        @DefaultValue("1m") Duration recoveryInterval,
        @DefaultValue("50") int jobsPageSize) {

    private static final int MAX_JOBS_PAGE_SIZE = 100;

    public ProcessingSettings {
        if (pollInterval == null || pollInterval.isZero() || pollInterval.isNegative()) {
            throw new IllegalArgumentException("Processing poll interval must be positive.");
        }
        if (concurrency < 1 || concurrency > 2) {
            throw new IllegalArgumentException("Processing concurrency must be 1 or 2.");
        }
        if (maxImageSize == null || maxImageSize.toBytes() < 1) {
            throw new IllegalArgumentException("Processing image size limit must be positive.");
        }
        if (maximumAttempts != 3) {
            throw new IllegalArgumentException("Processing jobs use three attempts.");
        }
        if (!positive(firstRetryDelay) || !positive(secondRetryDelay)) {
            throw new IllegalArgumentException("Processing retry delays must be positive.");
        }
        if (stuckRunningLimit == null || stuckRunningLimit.isZero() || stuckRunningLimit.isNegative()
                || recoveryInterval == null || recoveryInterval.isZero() || recoveryInterval.isNegative()) {
            throw new IllegalArgumentException("Processing recovery durations must be positive.");
        }
        if (jobsPageSize < 1 || jobsPageSize > MAX_JOBS_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "Processing jobs page size must be between 1 and " + MAX_JOBS_PAGE_SIZE + ".");
        }
    }

    public List<Duration> retryDelays() {
        return List.of(firstRetryDelay, secondRetryDelay);
    }

    private static boolean positive(Duration duration) {
        return duration != null && !duration.isZero() && !duration.isNegative();
    }
}
