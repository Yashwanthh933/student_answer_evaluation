package com.answerscripts.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import com.answerscripts.processing.ProcessingJobException;
import jakarta.validation.Valid;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.MapBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void validationResponseIncludesFieldErrors() throws Exception {
        MapBindingResult binding = new MapBindingResult(Map.of("name", ""), "request");
        binding.rejectValue("name", "NotBlank", "Name is required.");
        MethodParameter parameter = new MethodParameter(
                GlobalExceptionHandlerTest.class.getDeclaredMethod("validationTarget", ValidationInput.class), 0);
        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(parameter, binding);
        MockHttpServletRequest request = request("/api/exams");

        ResponseEntity<Object> response = handler.handleMethodArgumentNotValid(
                exception, new HttpHeaders(), HttpStatus.BAD_REQUEST, new ServletWebRequest(request));

        assertEquals(400, response.getStatusCode().value());
        ApiErrorResponse body = (ApiErrorResponse) response.getBody();
        assertEquals("name: Name is required.", body.message());
        assertEquals("/api/exams", body.path());
        assertEquals("Bad Request", body.error());
    }

    @Test
    void preservesExistingNotFoundStatusAndMessage() {
        ResponseStatusException exception = new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");

        ResponseEntity<ApiErrorResponse> response = handler.handleResponseStatus(exception, request("/api/exams/1"));

        assertEquals(404, response.getStatusCode().value());
        assertEquals("Exam not found.", response.getBody().message());
        assertEquals("/api/exams/1", response.getBody().path());
    }

    @Test
    void returnsCleanForbiddenConflictAndProcessingErrors() {
        ResponseEntity<ApiErrorResponse> forbidden = handler.handleAccessDenied(
                new AccessDeniedException("internal detail"), request("/api/settings"));
        ResponseEntity<ApiErrorResponse> conflict = handler.handleDuplicate(
                new DuplicateResourceException("This exam already exists."), request("/api/exams"));
        ResponseEntity<ApiErrorResponse> processing = handler.handleProcessingJob(
                new ProcessingJobException(HttpStatus.CONFLICT, "A job already exists."), request("/api/processing"));

        assertEquals(403, forbidden.getStatusCode().value());
        assertEquals("You do not have permission to perform this action.", forbidden.getBody().message());
        assertEquals(409, conflict.getStatusCode().value());
        assertEquals("This exam already exists.", conflict.getBody().message());
        assertEquals(409, processing.getStatusCode().value());
        assertEquals("A job already exists.", processing.getBody().message());
    }

    @Test
    void unexpectedErrorsDoNotExposeExceptionDetails() {
        ResponseEntity<ApiErrorResponse> response = handler.handleUnexpected(
                new IllegalStateException("private database detail"), request("/api/exams"));

        assertEquals(500, response.getStatusCode().value());
        assertEquals("An unexpected error occurred.", response.getBody().message());
        assertFalse(response.getBody().message().contains("private database detail"));
        assertTrue(response.getBody().timestamp() != null);
    }

    private static MockHttpServletRequest request(String path) {
        return new MockHttpServletRequest("GET", path);
    }

    private static void validationTarget(@Valid ValidationInput request) {}

    private record ValidationInput(String name) {}
}
