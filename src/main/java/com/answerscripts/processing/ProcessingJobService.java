package com.answerscripts.processing;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.answerscripts.admin.ModelCredentialProvider;
import com.answerscripts.admin.ModelSettingsService;
import com.answerscripts.marking.MarkingService;
import com.answerscripts.marking.MarkingService.MarkingMode;
import com.answerscripts.marking.MarkingService.MarkingOutcome;
import com.answerscripts.transcription.TranscriptionService;
import com.answerscripts.transcription.TranscriptionService.ReadOutcome;
import com.answerscripts.transcription.TranscriptionService.ReadModel;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProcessingJobService {

    private final org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(ProcessingJobService.class);

    private final ProcessingJobRepository repository;
    private final TranscriptionService transcriptionService;
    private final MarkingService markingService;
    private final ModelSettingsService modelSettingsService;
    private final ProcessingSettings settings;
    private final ProcessingAutomationService automationService;
    private final ModelCredentialProvider credentialProvider;

    public ProcessingJobService(
            ProcessingJobRepository repository,
            TranscriptionService transcriptionService,
            MarkingService markingService,
            ModelSettingsService modelSettingsService,
            ProcessingSettings settings,
            ProcessingAutomationService automationService,
            ModelCredentialProvider credentialProvider) {
        this.repository = repository;
        this.transcriptionService = transcriptionService;
        this.markingService = markingService;
        this.modelSettingsService = modelSettingsService;
        this.settings = settings;
        this.automationService = automationService;
        this.credentialProvider = credentialProvider;
    }

    public JobView queueRead(UUID submissionId, String username) {
        Integer pageCount = repository.pageCount(submissionId);
        if (pageCount == null) {
            throw new ProcessingJobException(HttpStatus.NOT_FOUND, "Submission not found.");
        }
        if (pageCount == 0) {
            throw new ProcessingJobException(HttpStatus.BAD_REQUEST, "This submission has no pages to read.");
        }
        UUID userId = repository.enabledUserId(username);
        if (userId == null) throw new ProcessingJobException(HttpStatus.UNAUTHORIZED, "Your account is unavailable.");
        UUID jobId = repository.insertReadJob(UUID.randomUUID(), submissionId, userId);
        if (jobId == null) {
            ProcessingJobRepository.JobRecord activeJob = repository.activeJob(submissionId, ProcessingJobType.READ);
            if (activeJob == null) {
                throw new ProcessingJobException(HttpStatus.CONFLICT, "A reading job could not be queued.");
            }
            return view(activeJob);
        }
        return getJob(jobId);
    }

    @Transactional
    public JobView queueMark(
            UUID submissionId, ProcessingMarkMode mode, UUID questionPaperId, String username) {
        if (!repository.submissionExists(submissionId)) {
            throw new ProcessingJobException(HttpStatus.NOT_FOUND, "Submission not found.");
        }
        UUID userId = repository.enabledUserId(username);
        if (userId == null) throw new ProcessingJobException(HttpStatus.UNAUTHORIZED, "Your account is unavailable.");

        ProcessingJobRepository.JobRecord activeJob = repository.activeJob(submissionId, ProcessingJobType.MARK);
        if (activeJob != null) return view(activeJob);

        UUID jobId;
        if (!repository.hasSuccessfulReading(submissionId)) {
            jobId = repository.insertMarkJob(UUID.randomUUID(), submissionId, mode, null, userId,
                    ProcessingJobStatus.FAILED, "Read the pages first");
        } else {
            UUID selectedPaperId;
            try {
                selectedPaperId = markingService.resolveQuestionPaperForSubmission(submissionId, questionPaperId);
            } catch (ResponseStatusException exception) {
                HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
                throw new ProcessingJobException(status == null ? HttpStatus.BAD_REQUEST : status,
                        exception.getReason() == null ? "The question paper selection is invalid." : exception.getReason());
            }
            jobId = repository.insertMarkJob(UUID.randomUUID(), submissionId, mode, selectedPaperId, userId,
                    ProcessingJobStatus.QUEUED, null);
        }
        if (jobId == null) {
            activeJob = repository.activeJob(submissionId, ProcessingJobType.MARK);
            if (activeJob == null) {
                throw new ProcessingJobException(HttpStatus.CONFLICT, "A marking job could not be queued.");
            }
            return view(activeJob);
        }
        return getJob(jobId);
    }

    public JobView getJob(UUID jobId) {
        ProcessingJobRepository.JobRecord job = repository.job(jobId);
        if (job == null) throw new ProcessingJobException(HttpStatus.NOT_FOUND, "Processing job not found.");
        return view(job);
    }

    public DashboardView dashboard() {
        return new DashboardView(repository.statusCounts(), repository.examProgress());
    }

    public JobsPageView listJobs(
            ProcessingJobStatus status, ProcessingJobType type, UUID examId, int page) {
        if (page < 0) {
            throw new ProcessingJobException(HttpStatus.BAD_REQUEST, "Page number cannot be negative.");
        }
        long offset = Math.multiplyExact((long) page, settings.jobsPageSize());
        long totalJobs = repository.countJobs(status, type, examId);
        List<ProcessingJobRepository.ProcessingListItem> jobs =
                repository.listJobs(status, type, examId, settings.jobsPageSize(), offset);
        return new JobsPageView(page, settings.jobsPageSize(), totalJobs, jobs);
    }

    @Transactional
    public JobView retryFailedJob(UUID jobId, String username) {
        ProcessingJobRepository.JobRecord original = repository.job(jobId);
        if (original == null) {
            throw new ProcessingJobException(HttpStatus.NOT_FOUND, "Processing job not found.");
        }
        if (original.status() != ProcessingJobStatus.FAILED) {
            throw new ProcessingJobException(HttpStatus.CONFLICT, "Only failed jobs can be retried.");
        }
        UUID userId = repository.enabledUserId(username);
        if (userId == null) throw new ProcessingJobException(HttpStatus.UNAUTHORIZED, "Your account is unavailable.");

        UUID retryId = repository.insertRetryJob(UUID.randomUUID(), jobId, userId);
        if (retryId != null) return getJob(retryId);

        ProcessingJobRepository.JobRecord existingRetry = repository.retryOfJob(jobId);
        if (existingRetry != null) return view(existingRetry);
        throw new ProcessingJobException(HttpStatus.CONFLICT,
                "A job of this type is already queued or running for the submission.");
    }

    @Transactional
    public ProcessingJobRepository.ClaimedJob claimNextJob() {
        return repository.claimNextJob();
    }

    public void processReadJob(ProcessingJobRepository.ClaimedJob job) {
        ModelSettingsService.ModelOption selected = modelForJob(job.id());
        ReadModel model = selected == null ? null : new ReadModel(selected.provider(), selected.modelName(),
                selected.endpoint(), selected.apiKeyEnv(), selected.canReadImages());
        ReadOutcome outcome = transcriptionService.readPagesForJob(
                job.submissionId(), job.id(), settings.maxImageSize().toBytes(), model);
        if (outcome.failureKind() == null) {
            automationService.completeSuccessfulRead(job,
                    outcome.run() == null ? null : outcome.run().id());
            return;
        }

        ProcessingJobStatus next = ProcessingJobStatus.RUNNING.afterFailure(
                outcome.failureKind().retryable(), job.attempts(), settings.maximumAttempts());
        if (next == ProcessingJobStatus.QUEUED) {
            Duration delay = settings.retryDelays().get(job.attempts() - 1);
            repository.retry(job.id(), job.attempts(), delay.toSeconds());
            return;
        }
        repository.finish(job.id(), job.attempts(), next,
                outcome.run() == null ? null : outcome.run().id(), null, outcome.failureReason());
    }

    public void processMarkJob(ProcessingJobRepository.ClaimedJob job) {
        if (job.markMode() == null) {
            repository.finish(job.id(), job.attempts(), ProcessingJobStatus.RUNNING.fail(),
                    null, null, "The marking mode is missing.");
            return;
        }
        if (!repository.hasSuccessfulReading(job.submissionId())) {
            repository.finish(job.id(), job.attempts(), ProcessingJobStatus.RUNNING.fail(),
                    null, null, "Read the pages first");
            return;
        }

        ModelSettingsService.ModelOption model = modelForJob(job.id());
        MarkingOutcome outcome = markingService.markForJob(job.submissionId(), job.questionPaperId(),
                MarkingMode.valueOf(job.markMode().name()), job.id(), model);
        if (outcome.failureKind() == null) {
            repository.finish(job.id(), job.attempts(), ProcessingJobStatus.RUNNING.succeed(), null,
                    outcome.run() == null ? null : outcome.run().id(), null);
            return;
        }

        ProcessingJobStatus next = ProcessingJobStatus.RUNNING.afterFailure(
                outcome.failureKind().retryable(), job.attempts(), settings.maximumAttempts());
        if (next == ProcessingJobStatus.QUEUED) {
            Duration delay = settings.retryDelays().get(job.attempts() - 1);
            repository.retry(job.id(), job.attempts(), delay.toSeconds());
            return;
        }
        repository.finish(job.id(), job.attempts(), next, null,
                outcome.run() == null ? null : outcome.run().id(), outcome.failureReason());
    }

    @Transactional
    public int recoverStuckJobs() {
        return repository.recoverStuckJobs(settings.stuckRunningLimit().toSeconds(), settings.maximumAttempts());
    }

    private JobView view(ProcessingJobRepository.JobRecord job) {
        return new JobView(job.id(), job.submissionId(), job.type(), job.markMode(), job.status(), job.attempts(),
                job.runAfter(), job.startedAt(), job.finishedAt(), job.failureReason(), job.resultRunId(),
                job.markingResultRunId(), job.questionPaperId(),
                job.queuedBy(), job.createdAt());
    }

    private ModelSettingsService.ModelOption modelForJob(UUID jobId) {
        ProcessingJobRepository.JobModel snapshot = repository.modelForJob(jobId);
        if (snapshot != null) {
            return modelOption(snapshot.provider(), snapshot.modelName(), snapshot.endpoint(),
                    snapshot.apiKeyEnv(), snapshot.canReadImages());
        }

        ModelSettingsService.SettingsView settingsView = modelSettingsService.getSettings();
        ModelSettingsService.ModelOption selected = settingsView.models().stream()
                .filter(model -> model.id().equals(settingsView.selectedModelId()))
                .findFirst()
                .orElse(null);
        if (selected == null) return null;

        ModelSettingsService.ModelOption model = modelOption(selected.provider(), selected.modelName(), selected.endpoint(),
                selected.apiKeyEnv(), selected.canReadImages());
        repository.saveModelSnapshot(jobId, model.provider(), model.modelName(), model.endpoint(),
                model.apiKeyEnv(), model.canReadImages());
        ProcessingJobRepository.JobModel saved = repository.modelForJob(jobId);
        if (saved == null) throw new IllegalStateException("Could not save the selected model for this job.");
        return modelOption(saved.provider(), saved.modelName(), saved.endpoint(), saved.apiKeyEnv(), saved.canReadImages());
    }

    private ModelSettingsService.ModelOption modelOption(
            String provider, String modelName, String endpoint, String apiKeyEnv, boolean canReadImages) {
        return new ModelSettingsService.ModelOption("processing-snapshot", provider, modelName, endpoint,
                apiKeyEnv, canReadImages, credentialProvider.isConfigured(apiKeyEnv));
    }

    public void failUnexpectedly(ProcessingJobRepository.ClaimedJob job, RuntimeException exception) {
        // Keep exception details out of logs because provider exceptions may contain request context.
        logger.error("Processing job {} failed unexpectedly ({})", job.id(), exception.getClass().getSimpleName());
        UUID readingRunId = job.type() == ProcessingJobType.READ ? repository.readingRunForJob(job.id()) : null;
        UUID markingRunId = job.type() == ProcessingJobType.MARK ? repository.markingRunForJob(job.id()) : null;
        repository.finish(job.id(), job.attempts(), ProcessingJobStatus.RUNNING.fail(), readingRunId, markingRunId,
                job.type() == ProcessingJobType.READ
                        ? "The reading job could not be completed. You can try again."
                        : "The marking job could not be completed. You can try again.");
    }

    public record JobView(UUID id, UUID submissionId, ProcessingJobType type, ProcessingMarkMode markMode,
            ProcessingJobStatus status, int attempts, String runAfter, String startedAt, String finishedAt,
            String failureReason, UUID resultRunId, UUID markingResultRunId, UUID questionPaperId,
            UUID queuedBy, String createdAt) {}

    public record DashboardView(
            ProcessingJobRepository.ProcessingStatusCounts counts,
            List<ProcessingJobRepository.ExamProgress> exams) {}

    public record JobsPageView(int page, int pageSize, long totalJobs,
            List<ProcessingJobRepository.ProcessingListItem> jobs) {}
}
