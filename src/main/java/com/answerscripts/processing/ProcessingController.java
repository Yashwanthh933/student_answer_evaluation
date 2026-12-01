package com.answerscripts.processing;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/processing")
public class ProcessingController {

    private final ProcessingJobService processingJobService;

    public ProcessingController(ProcessingJobService processingJobService) {
        this.processingJobService = processingJobService;
    }

    @GetMapping("/dashboard")
    DashboardResponse dashboard(Authentication authentication) {
        return new DashboardResponse(canRetry(authentication), processingJobService.dashboard());
    }

    @GetMapping("/jobs")
    JobsResponse jobs(
            @RequestParam(required = false) ProcessingJobStatus status,
            @RequestParam(required = false) ProcessingJobType type,
            @RequestParam(required = false) UUID examId,
            @RequestParam(defaultValue = "0") int page,
            Authentication authentication) {
        return new JobsResponse(canRetry(authentication),
                processingJobService.listJobs(status, type, examId, page));
    }

    @PostMapping("/jobs/{jobId}/retry")
    ProcessingJobService.JobView retry(@PathVariable UUID jobId, Authentication authentication) {
        return processingJobService.retryFailedJob(jobId, authentication.getName());
    }

    private static boolean canRetry(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_EXAM_CONTROLLER"::equals);
    }

    public record DashboardResponse(boolean canRetry, ProcessingJobService.DashboardView dashboard) {}
    public record JobsResponse(boolean canRetry, ProcessingJobService.JobsPageView page) {}
}
