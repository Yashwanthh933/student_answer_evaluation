package com.answerscripts.submission;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/branch-submissions")
public class BranchSubmissionController {

    private final BranchSubmissionService branchSubmissionService;

    public BranchSubmissionController(BranchSubmissionService branchSubmissionService) {
        this.branchSubmissionService = branchSubmissionService;
    }

    @GetMapping("/exams")
    List<BranchSubmissionService.ExamOption> exams(
            @RequestParam int year, Authentication authentication) {
        return branchSubmissionService.exams(authentication.getName(), year);
    }

    @GetMapping("/exams/{examId}")
    BranchSubmissionService.ExamSubmissions submissions(
            @PathVariable UUID examId, @RequestParam(defaultValue = "0") int page, Authentication authentication) {
        return branchSubmissionService.submissions(authentication.getName(), examId, page);
    }
}
