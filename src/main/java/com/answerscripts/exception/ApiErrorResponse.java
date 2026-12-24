package com.answerscripts.exception;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

public record ApiErrorResponse(
        Instant timestamp, int statusCode, String error, String message, String path) {

    public static ApiErrorResponse of(HttpStatusCode status, String message, String path) {
        HttpStatus knownStatus = HttpStatus.resolve(status.value());
        String error = knownStatus == null ? "HTTP " + status.value() : knownStatus.getReasonPhrase();
        return new ApiErrorResponse(Instant.now(), status.value(), error, message, path);
    }
}
