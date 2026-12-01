package com.answerscripts.processing;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class ProcessingAutomationServiceTest {

    @Test
    void firstIdentificationQueuesReadAsSystemAndAcceptsExistingActiveRead() {
        ProcessingJobRepository repository = mock(ProcessingJobRepository.class);
        ProcessingAutomationService service = new ProcessingAutomationService(repository);
        UUID submissionId = UUID.randomUUID();
        when(repository.pageCount(submissionId)).thenReturn(2);
        when(repository.insertReadJob(any(UUID.class), eq(submissionId), eq(null))).thenReturn(null);
        when(repository.activeJob(submissionId, ProcessingJobType.READ)).thenReturn(
                new ProcessingJobRepository.JobRecord(UUID.randomUUID(), submissionId, ProcessingJobType.READ,
                        null, ProcessingJobStatus.QUEUED, 0, null, null, null, null,
                        null, null, null, null, "now"));

        assertDoesNotThrow(() -> service.queueReadAfterIdentification(submissionId));

        verify(repository).insertReadJob(any(UUID.class), eq(submissionId), eq(null));
    }

    @Test
    void successfulReadAndRubricMarkQueueAreWrittenInOrder() {
        ProcessingJobRepository repository = mock(ProcessingJobRepository.class);
        ProcessingAutomationService service = new ProcessingAutomationService(repository);
        UUID submissionId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID readingRunId = UUID.randomUUID();
        ProcessingJobRepository.ClaimedJob job = new ProcessingJobRepository.ClaimedJob(
                jobId, submissionId, ProcessingJobType.READ, null, null, 1);

        service.completeSuccessfulRead(job, readingRunId);

        InOrder calls = inOrder(repository);
        calls.verify(repository).finish(jobId, 1, ProcessingJobStatus.SUCCEEDED,
                readingRunId, null, null);
        calls.verify(repository).queueRubricMarkIfPresent(any(UUID.class), eq(submissionId));
    }
}
