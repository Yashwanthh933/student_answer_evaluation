package com.answerscripts.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.answerscripts.admin.ModelSettingsService;
import com.answerscripts.marking.MarkingService;
import com.answerscripts.transcription.TranscriptionService;
import com.answerscripts.transcription.TranscriptionService.ReadOutcome;
import com.answerscripts.transcription.TranscriptionService.RunView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.util.unit.DataSize;

class ProcessingJobServiceTest {

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void unexpectedExceptionMessagesDoNotReachFailureReasonsOrLogs(CapturedOutput output) {
        ProcessingJobRepository repository = mock(ProcessingJobRepository.class);
        UUID submissionId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        var job = new ProcessingJobRepository.ClaimedJob(
                jobId, submissionId, ProcessingJobType.READ, null, null, 1);
        String keyMarker = "test-api-key-marker";
        String imageMarker = "test-page-image-marker";
        ProcessingJobService service = service(repository, mock(ProcessingAutomationService.class));

        service.failUnexpectedly(job, new RuntimeException(keyMarker + " " + imageMarker));

        verify(repository).finish(jobId, 1, ProcessingJobStatus.FAILED, null, null,
                "The reading job could not be completed. You can try again.");
        String capturedLogs = output.getOut() + output.getErr();
        assertFalse(capturedLogs.contains(keyMarker));
        assertFalse(capturedLogs.contains(imageMarker));
    }

    @Test
    void retryingFailedJobCreatesOneNewHistoryRowAndReturnsItOnRepeatedRequests() {
        ProcessingJobRepository repository = mock(ProcessingJobRepository.class);
        UUID submissionId = UUID.randomUUID();
        UUID failedId = UUID.randomUUID();
        UUID retryId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        var failed = new ProcessingJobRepository.JobRecord(failedId, submissionId, ProcessingJobType.MARK,
                ProcessingMarkMode.RUBRIC, ProcessingJobStatus.FAILED, 3, null, "then", "now",
                "temporary provider error", null, null, UUID.randomUUID(), userId, "then");
        var retry = new ProcessingJobRepository.JobRecord(retryId, submissionId, ProcessingJobType.MARK,
                ProcessingMarkMode.RUBRIC, ProcessingJobStatus.QUEUED, 0, "now", null, null,
                null, null, null, failed.questionPaperId(), userId, "now");
        when(repository.job(failedId)).thenReturn(failed);
        when(repository.job(retryId)).thenReturn(retry);
        when(repository.enabledUserId("controller")).thenReturn(userId);
        when(repository.insertRetryJob(any(UUID.class), eq(failedId), eq(userId)))
                .thenReturn(retryId, (UUID) null);
        when(repository.retryOfJob(failedId)).thenReturn(retry);
        ProcessingJobService service = service(repository, mock(ProcessingAutomationService.class));

        assertEquals(retryId, service.retryFailedJob(failedId, "controller").id());
        assertEquals(retryId, service.retryFailedJob(failedId, "controller").id());

        verify(repository, org.mockito.Mockito.times(2))
                .insertRetryJob(any(UUID.class), eq(failedId), eq(userId));
        verify(repository).retryOfJob(failedId);
    }

    @Test
    void onlyFailedJobsCanBeRetried() {
        ProcessingJobRepository repository = mock(ProcessingJobRepository.class);
        UUID submissionId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        when(repository.job(jobId)).thenReturn(new ProcessingJobRepository.JobRecord(jobId, submissionId,
                ProcessingJobType.READ, null, ProcessingJobStatus.RUNNING, 1, null, "now", null,
                null, null, null, null, null, "now"));

        ProcessingJobException error = assertThrows(ProcessingJobException.class,
                () -> service(repository, mock(ProcessingAutomationService.class))
                        .retryFailedJob(jobId, "controller"));

        assertEquals(HttpStatus.CONFLICT, error.status());
        verify(repository, org.mockito.Mockito.never()).insertRetryJob(any(UUID.class), eq(jobId), any());
    }

    private static ProcessingJobService service(
            ProcessingJobRepository repository, ProcessingAutomationService automationService) {
        return new ProcessingJobService(repository, mock(TranscriptionService.class),
                mock(MarkingService.class), mock(ModelSettingsService.class),
                new ProcessingSettings(Duration.ofSeconds(1), 2, DataSize.ofMegabytes(18), 3,
                        Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofMinutes(1), 50),
                automationService, mock(com.answerscripts.admin.ModelCredentialProvider.class));
    }

    @Test
    void successfulReadDelegatesTransactionalAutomaticHandoff() {
        ProcessingJobRepository repository = mock(ProcessingJobRepository.class);
        TranscriptionService transcriptionService = mock(TranscriptionService.class);
        ModelSettingsService modelSettingsService = mock(ModelSettingsService.class);
        ProcessingAutomationService automationService = mock(ProcessingAutomationService.class);
        ProcessingJobService service = new ProcessingJobService(repository,
                transcriptionService, mock(MarkingService.class), modelSettingsService,
                new ProcessingSettings(Duration.ofSeconds(1), 2, DataSize.ofMegabytes(18), 3,
                        Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15), Duration.ofMinutes(1), 50),
                automationService, mock(com.answerscripts.admin.ModelCredentialProvider.class));
        UUID submissionId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        ProcessingJobRepository.ClaimedJob job = new ProcessingJobRepository.ClaimedJob(
                jobId, submissionId, ProcessingJobType.READ, null, null, 1);
        RunView run = new RunView(runId, "provider", "model", "now", true, List.of(), null);
        when(modelSettingsService.getSettings()).thenReturn(new ModelSettingsService.SettingsView(List.of(), null));
        when(transcriptionService.readPagesForJob(eq(submissionId), eq(jobId), any(Long.class), eq(null)))
                .thenReturn(new ReadOutcome(run, null, null));

        service.processReadJob(job);

        verify(automationService).completeSuccessfulRead(job, runId);
    }

    @Test
    void markingWithoutSuccessfulReadingFailsImmediatelyWithPlainReason() {
        ProcessingJobRepository repository = mock(ProcessingJobRepository.class);
        UUID submissionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String reason = "Read the pages first";
        when(repository.submissionExists(submissionId)).thenReturn(true);
        when(repository.enabledUserId("controller")).thenReturn(userId);
        when(repository.activeJob(submissionId, ProcessingJobType.MARK)).thenReturn(null);
        when(repository.hasSuccessfulReading(submissionId)).thenReturn(false);
        when(repository.insertMarkJob(any(UUID.class), eq(submissionId), eq(ProcessingMarkMode.RUBRIC),
                eq(null), eq(userId), eq(ProcessingJobStatus.FAILED), eq(reason)))
                .thenAnswer(call -> call.getArgument(0));
        when(repository.job(any(UUID.class))).thenAnswer(call -> {
            UUID jobId = call.getArgument(0);
            return new ProcessingJobRepository.JobRecord(jobId, submissionId, ProcessingJobType.MARK,
                    ProcessingMarkMode.RUBRIC, ProcessingJobStatus.FAILED, 0, null, null,
                    "now", reason, null, null, null, userId, "now");
        });

        ProcessingJobService service = new ProcessingJobService(repository,
                mock(TranscriptionService.class), mock(MarkingService.class),
                mock(ModelSettingsService.class), new ProcessingSettings(Duration.ofSeconds(1), 2,
                DataSize.ofMegabytes(18), 3, Duration.ofMinutes(1), Duration.ofMinutes(5),
                Duration.ofMinutes(15), Duration.ofMinutes(1), 50), mock(ProcessingAutomationService.class),
                mock(com.answerscripts.admin.ModelCredentialProvider.class));
        ProcessingJobService.JobView job = service.queueMark(submissionId, ProcessingMarkMode.RUBRIC,
                null, "controller");

        assertEquals(ProcessingJobStatus.FAILED, job.status());
        assertEquals(reason, job.failureReason());
        assertEquals(ProcessingMarkMode.RUBRIC, job.markMode());
        verify(repository).insertMarkJob(any(UUID.class), eq(submissionId), eq(ProcessingMarkMode.RUBRIC),
                eq(null), eq(userId), eq(ProcessingJobStatus.FAILED), eq(reason));
    }
}
