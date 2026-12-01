package com.answerscripts.processing;

import org.springframework.http.HttpStatus;

public class ProcessingJobException extends RuntimeException {

    private final HttpStatus status;

    public ProcessingJobException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
