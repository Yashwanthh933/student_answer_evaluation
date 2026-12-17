package com.answerscripts.review;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class FinalMarksController {

    private final FinalMarksService service;

    public FinalMarksController(FinalMarksService service) {
        this.service = service;
    }

    @PostMapping("/api/my-reviews/{submissionId}/approve")
    FinalMarksService.FinalResult approve(
            @PathVariable UUID submissionId, Authentication authentication) {
        return service.approve(submissionId, authentication.getName());
    }

    @GetMapping("/api/review-results/{submissionId}")
    FinalMarksService.FinalResult result(
            @PathVariable UUID submissionId, Authentication authentication) {
        return service.finalResult(submissionId, authentication.getName(), role(authentication));
    }

    @PostMapping("/api/review-results/{submissionId}/marks")
    FinalMarksService.FinalResult correct(
            @PathVariable UUID submissionId, @Valid @RequestBody CorrectionRequest request,
            Authentication authentication) {
        return service.correctMark(submissionId, authentication.getName(), request.question(), request.marks(),
                request.reason());
    }

    private String role(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority().replaceFirst("^ROLE_", ""))
                .filter(role -> role.equals("FACULTY") || role.equals("EXAM_CONTROLLER") || role.equals("SUPER_ADMIN"))
                .findFirst()
                .orElse("");
    }

    public record CorrectionRequest(
            @NotBlank @Size(max = 80) String question,
            @NotNull @DecimalMin("0") BigDecimal marks,
            @NotBlank @Size(max = 500) String reason) {}
}
