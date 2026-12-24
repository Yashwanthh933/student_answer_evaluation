package com.answerscripts.review;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/my-reviews")
public class FacultyReviewController {

    private final FacultyReviewService service;

    public FacultyReviewController(FacultyReviewService service) {
        this.service = service;
    }

    @GetMapping("/{submissionId}")
    FacultyReviewService.ReviewDetail open(
            @PathVariable UUID submissionId, Authentication authentication) {
        return service.openReview(submissionId, authentication.getName());
    }

    @PostMapping("/{submissionId}/marks")
    FacultyReviewService.ReviewDetail changeMark(
            @PathVariable UUID submissionId, @Valid @RequestBody MarkChangeRequest request,
            Authentication authentication) {
        return service.changeMark(submissionId, authentication.getName(), request.question(), request.marks(),
                request.reason());
    }

    @PostMapping("/{submissionId}/marks/batch")
    FinalMarksService.FinalResult changeMarks(
            @PathVariable UUID submissionId, @Valid @RequestBody List<@Valid BatchMarkRequest> requests,
            Authentication authentication) {
        List<FacultyReviewService.BatchMark> marks = requests == null ? null : requests.stream()
                .map(request -> request == null ? null : new FacultyReviewService.BatchMark(
                        request.question(), request.marks()))
                .toList();
        return service.changeMarks(submissionId, authentication.getName(), marks);
    }

    @GetMapping("/{submissionId}/pages/{pageNumber}/image")
    ResponseEntity<org.springframework.core.io.Resource> pageImage(
            @PathVariable UUID submissionId, @PathVariable int pageNumber, Authentication authentication) {
        FacultyReviewService.PageImage page = service.pageImage(submissionId, pageNumber, authentication.getName());
        try {
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .contentType(MediaType.parseMediaType(page.contentType()))
                    .body(page.resource());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                    "Stored page has an invalid content type.", exception);
        }
    }

    public record MarkChangeRequest(
            @NotBlank @Size(max = 80) String question,
            @NotNull @DecimalMin("0") BigDecimal marks,
            @Size(max = 500) String reason) {}

    public record BatchMarkRequest(
            @NotBlank @Size(max = 80) String question,
            @NotNull @DecimalMin("0") BigDecimal marks) {}
}
