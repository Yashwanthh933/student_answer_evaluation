package com.answerscripts.processing;

public enum ProcessingJobStatus {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED;

    public ProcessingJobStatus claim() {
        if (this != QUEUED) throw new IllegalStateException("Only a queued job can start.");
        return RUNNING;
    }

    public ProcessingJobStatus succeed() {
        if (this != RUNNING) throw new IllegalStateException("Only a running job can succeed.");
        return SUCCEEDED;
    }

    public ProcessingJobStatus fail() {
        if (this != RUNNING) throw new IllegalStateException("Only a running job can fail.");
        return FAILED;
    }

    public ProcessingJobStatus afterFailure(boolean retryable, int attempts, int maximumAttempts) {
        if (this != RUNNING) throw new IllegalStateException("Only a running job can fail.");
        return retryable && attempts < maximumAttempts ? QUEUED : FAILED;
    }
}
