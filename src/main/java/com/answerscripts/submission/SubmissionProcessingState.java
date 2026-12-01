package com.answerscripts.submission;

public enum SubmissionProcessingState {
    QUEUED,
    RUNNING,
    SUCCEEDED,
    FAILED,
    WAITING_FOR_RUBRIC
}
