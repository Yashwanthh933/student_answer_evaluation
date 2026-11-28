package com.answerscripts.student;

import java.security.Principal;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/submission-browser/submissions/{submissionId}/student-link")
public class StudentLinkCorrectionController {

    private final StudentLinkCorrectionService correctionService;
    private final StudentConfirmationService confirmationService;

    public StudentLinkCorrectionController(
            StudentLinkCorrectionService correctionService,
            StudentConfirmationService confirmationService) {
        this.correctionService = correctionService;
        this.confirmationService = confirmationService;
    }

    @GetMapping
    public StudentLinkCorrectionService.StudentLinkDetails details(
            @PathVariable UUID submissionId, Authentication authentication) {
        return correctionService.details(submissionId, scannerUsername(authentication));
    }

    @PostMapping("/check")
    public StudentConfirmationService.StudentCheckView check(
            @PathVariable UUID submissionId, @RequestBody CheckRequest request) {
        return confirmationService.checkForCorrection(submissionId, request.rollNumber());
    }

    @PostMapping("/correct")
    public StudentLinkCorrectionService.CorrectionResult correct(
            @PathVariable UUID submissionId, Principal principal, @RequestBody CorrectRequest request) {
        return correctionService.correct(submissionId, principal.getName(), request.rollNumber(),
                request.confirmBranchYearMismatch(), request.confirmDuplicate());
    }

    private static String scannerUsername(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_SCANNER"::equals) ? authentication.getName() : null;
    }

    public record CheckRequest(String rollNumber) {}
    public record CorrectRequest(String rollNumber, boolean confirmBranchYearMismatch, boolean confirmDuplicate) {}
}
