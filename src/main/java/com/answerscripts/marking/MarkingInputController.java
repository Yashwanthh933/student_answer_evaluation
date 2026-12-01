package com.answerscripts.marking;

import java.util.List;
import java.util.UUID;

import com.answerscripts.processing.ProcessingJobService;
import com.answerscripts.processing.ProcessingMarkMode;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/marking/submissions")
public class MarkingInputController {

    private final MarkingInputService markingInputService;
    private final MarkingService markingService;
    private final ProcessingJobService processingJobService;

    public MarkingInputController(
            MarkingInputService markingInputService,
            MarkingService markingService,
            ProcessingJobService processingJobService) {
        this.markingInputService = markingInputService;
        this.markingService = markingService;
        this.processingJobService = processingJobService;
    }

    @GetMapping("/{submissionId}/inputs")
    MarkingInputService.MarkingInputs getInputs(@PathVariable UUID submissionId) {
        return markingInputService.getInputs(submissionId);
    }

    @GetMapping("/{submissionId}/latest")
    LatestMarkingResponse getLatestRun(@PathVariable UUID submissionId) {
        return new LatestMarkingResponse(markingService.latestRun(submissionId));
    }

    @GetMapping("/{submissionId}/runs")
    List<MarkingService.MarkingRunSummary> listRuns(@PathVariable UUID submissionId) {
        return markingService.listRuns(submissionId);
    }

    @GetMapping("/{submissionId}/runs/{runId}")
    MarkingService.MarkingRunView getRun(@PathVariable UUID submissionId, @PathVariable UUID runId) {
        return markingService.getRun(submissionId, runId);
    }

    @PostMapping("/{submissionId}/runs")
    ProcessingJobService.JobView markAnswers(
            @PathVariable UUID submissionId,
            @RequestBody MarkAnswersRequest request,
            Authentication authentication) {
        return processingJobService.queueMark(submissionId, ProcessingMarkMode.NO_RUBRIC,
                request.questionPaperId(), authentication.getName());
    }

    @PostMapping("/{submissionId}/rubric-runs")
    ProcessingJobService.JobView markWithRubric(
            @PathVariable UUID submissionId,
            @RequestBody MarkAnswersRequest request,
            Authentication authentication) {
        return processingJobService.queueMark(submissionId, ProcessingMarkMode.RUBRIC,
                request.questionPaperId(), authentication.getName());
    }

    public record MarkAnswersRequest(UUID questionPaperId) {}

    public record LatestMarkingResponse(MarkingService.MarkingRunView latestRun) {}
}
