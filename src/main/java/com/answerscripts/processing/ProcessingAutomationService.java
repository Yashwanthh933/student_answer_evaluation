package com.answerscripts.processing;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProcessingAutomationService {

    private final ProcessingJobRepository repository;

    public ProcessingAutomationService(ProcessingJobRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void queueReadAfterIdentification(UUID submissionId) {
        Integer pageCount = repository.pageCount(submissionId);
        if (pageCount == null || pageCount == 0) {
            throw new ProcessingJobException(HttpStatus.CONFLICT,
                    "The identified submission has no pages to read.");
        }

        UUID jobId = repository.insertReadJob(UUID.randomUUID(), submissionId, null);
        if (jobId == null && repository.activeJob(submissionId, ProcessingJobType.READ) == null) {
            throw new ProcessingJobException(HttpStatus.CONFLICT,
                    "A reading job could not be queued.");
        }
    }

    @Transactional
    public void completeSuccessfulRead(
            ProcessingJobRepository.ClaimedJob job, UUID readingRunId) {
        repository.finish(job.id(), job.attempts(), ProcessingJobStatus.RUNNING.succeed(),
                readingRunId, null, null);
        repository.queueRubricMarkIfPresent(UUID.randomUUID(), job.submissionId());
    }
}
