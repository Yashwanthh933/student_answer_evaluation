package com.answerscripts.student;

import java.security.Principal;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/submissions/{submissionId}/student-confirmation")
public class StudentConfirmationController {

    private final StudentConfirmationService confirmationService;

    public StudentConfirmationController(StudentConfirmationService confirmationService) {
        this.confirmationService = confirmationService;
    }

    @GetMapping
    public StudentConfirmationService.ConfirmationPageView page(@PathVariable UUID submissionId, Principal principal) {
        return confirmationService.page(submissionId, principal.getName());
    }

    @PostMapping("/check")
    public StudentConfirmationService.StudentCheckView check(
            @PathVariable UUID submissionId, Principal principal, @RequestBody CheckRequest request) {
        return confirmationService.check(submissionId, principal.getName(), request.rollNumber());
    }

    @PostMapping("/confirm")
    public StudentConfirmationService.ConfirmationResult confirm(
            @PathVariable UUID submissionId, Principal principal, @RequestBody ConfirmRequest request) {
        return confirmationService.confirm(submissionId, principal.getName(), request.rollNumber(),
                request.confirmBranchYearMismatch(), request.confirmDuplicate());
    }

    public record CheckRequest(String rollNumber) {}

    public record ConfirmRequest(String rollNumber, boolean confirmBranchYearMismatch, boolean confirmDuplicate) {}
}
