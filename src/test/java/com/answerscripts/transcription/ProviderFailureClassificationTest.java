package com.answerscripts.transcription;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ProviderFailureClassificationTest {

    @Test
    void retriesOnlyTemporaryHttpFailures() {
        assertEquals(ReadFailureKind.PERMANENT, ModelProviderClient.failureKind(401));
        assertEquals(ReadFailureKind.PERMANENT, ModelProviderClient.failureKind(403));
        assertEquals(ReadFailureKind.PERMANENT, ModelProviderClient.failureKind(404));
        assertEquals(ReadFailureKind.RETRYABLE, ModelProviderClient.failureKind(408));
        assertEquals(ReadFailureKind.RETRYABLE, ModelProviderClient.failureKind(429));
        assertEquals(ReadFailureKind.RETRYABLE, ModelProviderClient.failureKind(503));
    }
}
