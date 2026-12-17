package com.answerscripts.review;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/review-assignments")
public class ReviewAssignmentController {

    private final ReviewAssignmentService service;

    public ReviewAssignmentController(ReviewAssignmentService service) {
        this.service = service;
    }

    @GetMapping("/exams/{examId}")
    ReviewAssignmentService.AssignmentOverview overview(
            @PathVariable UUID examId, @RequestParam(defaultValue = "0") int page) {
        return service.assignmentOverview(examId, page);
    }

    @PostMapping("/exams/{examId}/distribute")
    @ResponseStatus(HttpStatus.OK)
    ReviewAssignmentService.DistributionResult distribute(
            @PathVariable UUID examId, @RequestBody DistributeRequest request, Authentication authentication) {
        return service.distribute(examId, request == null ? null : request.facultyUserIds(), authentication.getName());
    }

    @PutMapping("/exams/{examId}/submissions/{submissionId}")
    ReviewAssignmentService.AssignmentView reassign(
            @PathVariable UUID examId,
            @PathVariable UUID submissionId,
            @RequestBody ReassignRequest request,
            Authentication authentication) {
        return service.reassign(examId, submissionId,
                request == null ? null : request.facultyUserId(), authentication.getName());
    }

    public record DistributeRequest(List<UUID> facultyUserIds) {}

    public record ReassignRequest(UUID facultyUserId) {}
}
