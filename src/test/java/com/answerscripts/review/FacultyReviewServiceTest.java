package com.answerscripts.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.answerscripts.marking.ChoiceRuleService;
import com.answerscripts.marking.MarkingService;
import com.answerscripts.marking.MarkingService.MarkingRunView;
import com.answerscripts.marking.MarkingService.MarkRow;
import com.answerscripts.review.FacultyReviewRepository.InitialReviewMark;
import com.answerscripts.review.FacultyReviewRepository.ReviewMark;
import com.answerscripts.rubric.RubricService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class FacultyReviewServiceTest {

    @Mock private ReviewAssignmentRepository assignmentRepository;
    @Mock private FacultyReviewRepository repository;
    @Mock private FinalMarksRepository finalMarksRepository;
    @Mock private FinalMarksService finalMarksService;
    @Mock private MarkingService markingService;
    @Mock private ChoiceRuleService choiceRuleService;
    @Mock private com.answerscripts.storage.FileStorage fileStorage;

    private FacultyReviewService service;
    @Mock private RubricService rubricService;
    private final UUID submissionId = UUID.randomUUID();
    private final UUID facultyId = UUID.randomUUID();
    private final UUID examId = UUID.randomUUID();
    private final UUID runId = UUID.randomUUID();
    private final MarkingRunView run = run();

    @BeforeEach
    void setUp() {
        service = new FacultyReviewService(assignmentRepository, repository, finalMarksRepository, finalMarksService,
                markingService, choiceRuleService, rubricService, fileStorage);
        lenient().when(rubricService.getRubric(examId)).thenReturn(new RubricService.RubricView(examId,
                "Q1 (5 marks)", "now", true, List.of("Q1"), List.of(),
                List.of(new RubricService.RubricUnit("Q1", bd("5")))));
        lenient().when(rubricService.analyzeRubric("Q1 (5 marks)")).thenReturn(
                new RubricService.RubricAnalysis(List.of("Q1"), List.of(),
                        List.of(new RubricService.RubricUnit("Q1", bd("5")))));
        lenient().when(choiceRuleService.sameLabel(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString())).thenAnswer(invocation -> {
                    String first = normalizeLabel(invocation.getArgument(0));
                    String second = normalizeLabel(invocation.getArgument(1));
                    return first.equals(second);
                });
    }

    @Test
    void openingAssignedScriptCapturesLatestSuccessfulRunAndSeedsAiMarksOnce() {
        FacultyReviewRepository.ReviewAssignment assignment = assignment(null);
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment);
        when(repository.latestSuccessfulMarkingRun(submissionId)).thenReturn(runId);
        when(markingService.getRun(submissionId, runId)).thenReturn(run);
        when(choiceRuleService.sameLabel("Q1", "Q1")).thenReturn(true);
        when(repository.setInitialMarkingRun(assignment.id(), runId)).thenReturn(true);
        when(repository.reviewMarks(submissionId)).thenReturn(List.of(mark("Q1", "2", "AI")));
        when(repository.pages(submissionId)).thenReturn(List.of());
        when(markingService.answersForRun(submissionId, runId)).thenReturn(List.of());
        when(choiceRuleService.summarize(examId, "rubric", "Q1 (5 marks)",
                List.of(new MarkRow("Q1", bd("5"), bd("2"), "Correct")), List.of()))
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("2"), bd("5"), List.of(), false));
        when(repository.hasNewerSuccessfulRun(submissionId, runId)).thenReturn(false);

        FacultyReviewService.ReviewDetail detail = service.openReview(submissionId, "faculty-a");

        assertEquals(submissionId.toString(), detail.submissionNumber());
        assertEquals(bd("2"), detail.questions().getFirst().currentMarks());
        assertEquals(bd("2"), detail.totalAwarded());
        verify(repository).insertInitialMarks(submissionId, facultyId,
                List.of(new InitialReviewMark("Q1", bd("2"), bd("5"))));
        verify(repository).setInitialMarkingRun(assignment.id(), runId);
    }

    @Test
    void laterAiRunDoesNotReplaceTheCapturedReview() {
        UUID originalRunId = UUID.randomUUID();
        FacultyReviewRepository.ReviewAssignment assignment = assignment(originalRunId);
        MarkingRunView original = new MarkingRunView(originalRunId, "test", "model", "now", true,
                List.of(new MarkRow("Q1", bd("5"), bd("1"), "Original AI result")), List.of(),
                "rubric", "Q1 (5 marks)", List.of(), bd("1"), bd("5"), List.of(), null);
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment);
        when(markingService.getRun(submissionId, originalRunId)).thenReturn(original);
        when(repository.reviewMarks(submissionId)).thenReturn(List.of(mark("Q1", "3", "FACULTY")));
        when(repository.pages(submissionId)).thenReturn(List.of());
        when(markingService.answersForRun(submissionId, originalRunId)).thenReturn(List.of());
        when(choiceRuleService.summarize(examId, "rubric", "Q1 (5 marks)",
                List.of(new MarkRow("Q1", bd("5"), bd("3"), "Original AI result")), List.of()))
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("3"), bd("5"), List.of(), false));
        when(repository.hasNewerSuccessfulRun(submissionId, originalRunId)).thenReturn(true);

        FacultyReviewService.ReviewDetail detail = service.openReview(submissionId, "faculty-a");

        assertEquals(bd("3"), detail.questions().getFirst().currentMarks());
        assertEquals(MarkSource.FACULTY, detail.questions().getFirst().source());
        assertEquals(true, detail.newerAiResultExists());
        verify(repository, never()).latestSuccessfulMarkingRun(submissionId);
        verify(repository, never()).insertInitialMarks(
                org.mockito.ArgumentMatchers.eq(submissionId), org.mockito.ArgumentMatchers.eq(facultyId),
                org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void savedExamRubricAndChoiceRulesAreUsedForNoRubricAiRun() {
        UUID originalRunId = UUID.randomUUID();
        FacultyReviewRepository.ReviewAssignment assignment = assignment(originalRunId);
        MarkingRunView noRubricRun = new MarkingRunView(originalRunId, "test", "model", "now", true,
                List.of(new MarkRow("Q1", bd("5"), bd("2"), "Correct")), List.of(),
                "no-rubric", null, List.of(), bd("2"), bd("5"), List.of(), null);
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment);
        when(markingService.getRun(submissionId, originalRunId)).thenReturn(noRubricRun);
        when(repository.reviewMarks(submissionId)).thenReturn(List.of(mark("Q1", "2", "AI")));
        when(repository.pages(submissionId)).thenReturn(List.of());
        when(markingService.answersForRun(submissionId, originalRunId)).thenReturn(List.of());
        when(choiceRuleService.summarize(examId, "rubric", "Q1 (5 marks)",
                List.of(new MarkRow("Q1", bd("5"), bd("2"), "Correct")), List.of()))
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("2"), bd("5"), List.of(), true));
        when(repository.hasNewerSuccessfulRun(submissionId, originalRunId)).thenReturn(false);

        FacultyReviewService.ReviewDetail detail = service.openReview(submissionId, "faculty-a");

        assertEquals(true, detail.choiceRulesApplied());
        verify(choiceRuleService).summarize(examId, "rubric", "Q1 (5 marks)",
                List.of(new MarkRow("Q1", bd("5"), bd("2"), "Correct")), List.of());
    }

    @Test
    void refusesScriptsNotAssignedToSignedInFaculty() {
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(null);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.openReview(submissionId, "faculty-a"));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(markingService, choiceRuleService);
    }

    @Test
    void anotherFacultyCannotLoadPageImage() {
        UUID otherFacultyId = UUID.randomUUID();
        when(assignmentRepository.enabledFacultyId("faculty-b")).thenReturn(otherFacultyId);
        when(repository.lockActiveAssignment(submissionId, otherFacultyId)).thenReturn(null);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.pageImage(submissionId, 1, "faculty-b"));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(fileStorage);
    }

    @Test
    void markChangeAllowsOptionalReasonAndCannotExceedMaximum() {
        UUID originalRunId = UUID.randomUUID();
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment(originalRunId));

        when(repository.lockReviewMark(submissionId, "Q1")).thenReturn(mark("Q1", "2", "AI"));
        ResponseStatusException aboveMaximum = assertThrows(ResponseStatusException.class,
                () -> service.changeMark(submissionId, "faculty-a", "Q1", bd("6"), null));
        assertEquals(HttpStatus.BAD_REQUEST, aboveMaximum.getStatusCode());
        verify(repository, never()).updateReviewMark(submissionId, "Q1", bd("6"), bd("5"), facultyId);
    }

    @Test
    void acceptedMarkChangeStoresHistoryAndReturnsUpdatedTotal() {
        UUID originalRunId = runId;
        FacultyReviewRepository.ReviewAssignment assignment = assignment(originalRunId);
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment);
        when(repository.lockReviewMark(submissionId, "Q1")).thenReturn(mark("Q1", "2", "AI"));
        when(markingService.getRun(submissionId, originalRunId)).thenReturn(run);
        when(repository.reviewMarks(submissionId)).thenReturn(List.of(mark("Q1", "4", "FACULTY")));
        when(repository.pages(submissionId)).thenReturn(List.of());
        when(markingService.answersForRun(submissionId, originalRunId)).thenReturn(List.of());
        when(choiceRuleService.summarize(examId, "rubric", "Q1 (5 marks)",
                List.of(new MarkRow("Q1", bd("5"), bd("4"), "Correct")), List.of()))
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("4"), bd("5"), List.of(), false));
        when(repository.hasNewerSuccessfulRun(submissionId, originalRunId)).thenReturn(false);

        FacultyReviewService.ReviewDetail detail = service.changeMark(
                submissionId, "faculty-a", "Q1", bd("4"), null);

        assertEquals(bd("4"), detail.totalAwarded());
        verify(repository).updateReviewMark(submissionId, "Q1", bd("4"), bd("5"), facultyId);
        verify(repository).insertMarkChange(submissionId, "Q1", bd("2"), bd("4"), bd("5"),
                null, facultyId);
    }

    @Test
    void batchMarkStoresEveryUnitAndReturnsTheChoiceAdjustedFinalTotal() {
        UUID originalRunId = UUID.randomUUID();
        String rubricText = "Q1 (5 marks)\nQ2 (7 marks)";
        FacultyReviewRepository.ReviewAssignment assignment = assignment(originalRunId);
        List<RubricService.RubricUnit> units = List.of(
                new RubricService.RubricUnit("Q1", bd("5")),
                new RubricService.RubricUnit("Q2", bd("7")));
        when(rubricService.getRubric(examId)).thenReturn(new RubricService.RubricView(
                examId, rubricText, "now", true, List.of("Q1", "Q2"), List.of(), units));
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment);
        when(finalMarksRepository.isFinalized(submissionId)).thenReturn(false);
        when(repository.lockReviewMarks(submissionId)).thenReturn(List.of(
                mark("Q1", "2", "AI"),
                new ReviewMark("Q2", bd("1"), bd("7"), MarkSource.AI)));
        var finalResult = new FinalMarksService.FinalResult(submissionId.toString(), List.of(
                new FinalMarksService.FinalMarkView("Q1", bd("4"), bd("5"), true),
                new FinalMarksService.FinalMarkView("Q2", bd("3"), bd("7"), false)),
                bd("7"), bd("12"), "faculty-a", "now", List.of(), false, true);
        when(finalMarksService.approve(submissionId, "faculty-a")).thenReturn(finalResult);

        FinalMarksService.FinalResult result = service.changeMarks(submissionId, "faculty-a", List.of(
                new FacultyReviewService.BatchMark("Q2", bd("3")),
                new FacultyReviewService.BatchMark("Q1", bd("4"))));

        assertEquals(bd("7"), result.totalAwarded());
        assertEquals(bd("12"), result.totalMaximum());
        verify(repository).updateReviewMark(submissionId, "Q1", bd("4"), bd("5"), facultyId);
        verify(repository).updateReviewMark(submissionId, "Q2", bd("3"), bd("7"), facultyId);
        verify(repository).insertMarkChange(submissionId, "Q1", bd("2"), bd("4"), bd("5"), null, facultyId);
        verify(repository).insertMarkChange(submissionId, "Q2", bd("1"), bd("3"), bd("7"), null, facultyId);
        verify(finalMarksService).approve(submissionId, "faculty-a");
    }

    @Test
    void batchMarkRejectsMissingAndOverMaximumRubricUnitsBeforeLockingRows() {
        UUID originalRunId = UUID.randomUUID();
        List<RubricService.RubricUnit> units = List.of(
                new RubricService.RubricUnit("Q1", bd("5")),
                new RubricService.RubricUnit("Q2", bd("7")));
        when(rubricService.getRubric(examId)).thenReturn(new RubricService.RubricView(
                examId, "Q1 (5 marks)\nQ2 (7 marks)", "now", true, List.of("Q1", "Q2"), List.of(), units));
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment(originalRunId));
        when(finalMarksRepository.isFinalized(submissionId)).thenReturn(false);

        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
                () -> service.changeMarks(submissionId, "faculty-a",
                        List.of(new FacultyReviewService.BatchMark("Q1", bd("2")))));
        ResponseStatusException aboveMaximum = assertThrows(ResponseStatusException.class,
                () -> service.changeMarks(submissionId, "faculty-a", List.of(
                        new FacultyReviewService.BatchMark("Q1", bd("2")),
                        new FacultyReviewService.BatchMark("Q2", bd("8")))));
        ResponseStatusException duplicate = assertThrows(ResponseStatusException.class,
                () -> service.changeMarks(submissionId, "faculty-a", List.of(
                        new FacultyReviewService.BatchMark("Q1", bd("2")),
                        new FacultyReviewService.BatchMark("1", bd("3")),
                        new FacultyReviewService.BatchMark("Q2", bd("1")))));
        ResponseStatusException unknown = assertThrows(ResponseStatusException.class,
                () -> service.changeMarks(submissionId, "faculty-a", List.of(
                        new FacultyReviewService.BatchMark("Q1", bd("2")),
                        new FacultyReviewService.BatchMark("Q9", bd("1")))));
        ResponseStatusException negative = assertThrows(ResponseStatusException.class,
                () -> service.changeMarks(submissionId, "faculty-a", List.of(
                        new FacultyReviewService.BatchMark("Q1", bd("-1")),
                        new FacultyReviewService.BatchMark("Q2", bd("1")))));

        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, aboveMaximum.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, duplicate.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, unknown.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, negative.getStatusCode());
        verify(repository, never()).lockReviewMarks(submissionId);
        verify(finalMarksService, never()).approve(submissionId, "faculty-a");
    }

    @Test
    void finalizedReviewRefusesFacultyMarkChanges() {
        UUID originalRunId = UUID.randomUUID();
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment(originalRunId));
        when(finalMarksRepository.isFinalized(submissionId)).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.changeMark(submissionId, "faculty-a", "Q1", bd("3"), "Correction"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(repository, never()).lockReviewMark(submissionId, "Q1");
        verify(repository, never()).updateReviewMark(submissionId, "Q1", bd("3"), bd("5"), facultyId);
    }

    private FacultyReviewRepository.ReviewAssignment assignment(UUID initialRunId) {
        return new FacultyReviewRepository.ReviewAssignment(UUID.randomUUID(), initialRunId, null,
                submissionId, examId);
    }

    private MarkingService.MarkingRunView run() {
        return new MarkingService.MarkingRunView(runId, "test", "model", "now", true,
                List.of(new MarkRow("Q1", bd("80"), bd("2"), "Correct")), List.of(),
                "rubric", "Q1 (5 marks)", List.of(), bd("2"), bd("80"), List.of(), null);
    }

    private FacultyReviewRepository.ReviewMark mark(String question, String marks, String source) {
        return new FacultyReviewRepository.ReviewMark(question, bd(marks), bd("5"), MarkSource.valueOf(source));
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    private String normalizeLabel(String label) {
        String normalized = label.trim().toUpperCase(Locale.ROOT);
        return normalized.startsWith("Q") ? normalized.substring(1) : normalized;
    }
}
