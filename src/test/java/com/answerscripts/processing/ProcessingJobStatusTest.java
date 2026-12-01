package com.answerscripts.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ProcessingJobStatusTest {

    @Test
    void attemptsRetryOnlyTemporaryFailuresUntilTheThirdAttempt() {
        assertEquals(ProcessingJobStatus.RUNNING, ProcessingJobStatus.QUEUED.claim());
        assertEquals(ProcessingJobStatus.QUEUED, ProcessingJobStatus.RUNNING.afterFailure(true, 1, 3));
        assertEquals(ProcessingJobStatus.QUEUED, ProcessingJobStatus.RUNNING.afterFailure(true, 2, 3));
        assertEquals(ProcessingJobStatus.FAILED, ProcessingJobStatus.RUNNING.afterFailure(true, 3, 3));
        assertEquals(ProcessingJobStatus.FAILED, ProcessingJobStatus.RUNNING.afterFailure(false, 1, 3));
        assertEquals(ProcessingJobStatus.SUCCEEDED, ProcessingJobStatus.RUNNING.succeed());
    }

    @Test
    void rejectsInvalidStatusTransitions() {
        assertThrows(IllegalStateException.class, ProcessingJobStatus.RUNNING::claim);
        assertThrows(IllegalStateException.class, ProcessingJobStatus.QUEUED::succeed);
        assertThrows(IllegalStateException.class,
                () -> ProcessingJobStatus.SUCCEEDED.afterFailure(true, 1, 3));
    }
}
