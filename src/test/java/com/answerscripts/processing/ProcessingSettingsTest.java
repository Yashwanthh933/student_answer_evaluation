package com.answerscripts.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.util.unit.DataSize;

class ProcessingSettingsTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ProcessingJobConfiguration.class);

    @Test
    void bindsAndValidatesProcessingDefaults() {
        contextRunner.run(context -> {
            assertNull(context.getStartupFailure());
            ProcessingSettings settings = context.getBean(ProcessingSettings.class);
            assertEquals(Duration.ofSeconds(1), settings.pollInterval());
            assertEquals(2, settings.concurrency());
            assertEquals(DataSize.ofMegabytes(18), settings.maxImageSize());
            assertEquals(Duration.ofMinutes(1), settings.retryDelays().getFirst());
            assertEquals(Duration.ofMinutes(5), settings.retryDelays().get(1));
            assertEquals(Duration.ofMinutes(15), settings.stuckRunningLimit());
            assertEquals(50, settings.jobsPageSize());
        });
    }

    @Test
    void refusesProcessingPageSizesOutsideTheSupportedRange() {
        contextRunner.withPropertyValues("app.processing.jobs-page-size=101").run(context ->
                assertTrue(context.getStartupFailure() != null));
    }

    @Test
    void refusesWorkerConcurrencyAboveTwo() {
        contextRunner.withPropertyValues("app.processing.concurrency=3").run(context ->
                assertTrue(context.getStartupFailure() != null));
    }
}
