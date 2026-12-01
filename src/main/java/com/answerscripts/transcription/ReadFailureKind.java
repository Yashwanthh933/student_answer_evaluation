package com.answerscripts.transcription;

public enum ReadFailureKind {
    PERMANENT,
    RETRYABLE;

    public boolean retryable() {
        return this == RETRYABLE;
    }
}
