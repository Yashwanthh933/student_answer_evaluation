package com.answerscripts.processing;

import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ProcessingJobExceptionHandler {

    @ExceptionHandler(ProcessingJobException.class)
    ResponseEntity<ProblemDetail> handle(ProcessingJobException exception) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(exception.status(), exception.getMessage());
        return ResponseEntity.status(exception.status()).body(body);
    }
}
