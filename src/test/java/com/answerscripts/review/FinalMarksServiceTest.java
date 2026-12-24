package com.answerscripts.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.answerscripts.marking.ChoiceRuleService;
import com.answerscripts.marking.MarkingService;
import com.answerscripts.marking.MarkingService.MarkingRunView;
import com.answerscripts.marking.MarkingService.MarkRow;
import com.answerscripts.rubric.RubricService;
import com.answerscripts.rubric.RubricService.RubricAnalysis;
import com.answerscripts.rubric.RubricService.RubricUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class FinalMarksServiceTest {

    @Mock private ReviewAssignmentRepository assignmentRepository;
    @Mock private FacultyReviewRepository facultyReviewRepository;
    @Mock private FinalMarksRepository repository;
    @Mock private MarkingService markingService;
    @Mock private ChoiceRuleService choiceRuleService;
    @Mock private RubricService rubricService;

    private final UUID submissionId = UUID.randomUUID();
    private final UUID facultyId = UUID.randomUUID();
    private final UUID controllerId = UUID.randomUUID();
    private final UUID examId = UUID.randomUUID();
    private final UUID runId = UUID.randomUUID();
    private final MarkingRunView run = new MarkingRunView(runId, "test", "model", "now", true,
            List.of(new MarkRow("Q1", bd("5"), bd("3"), "AI")), List.of(),
            "rubric", "Q1 (5 marks)", List.of(), bd("3"), bd("5"), List.of(), null);
    private final List<RubricUnit> units = List.of(new RubricUnit("Q1", bd("5")));
    private FinalMarksService service;

    @BeforeEach
    void setUp() {
        service = new FinalMarksService(assignmentRepository, facultyReviewRepository, repository,
                markingService, choiceRuleService, rubricService);
    }

    @Test
    void approvalWritesFinalMarksAndTotalUsingTheSavedRubricAndChoiceTotal() {
        var assignment = assignment();
        var rubric = rubric(true);
        when(assignmentRepository.enabledFacultyId("faculty")).thenReturn(facultyId);
        when(facultyReviewRepository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment);
        when(repository.isFinalized(submissionId)).thenReturn(false);
        when(rubricService.getRubric(examId)).thenReturn(rubric);
        when(facultyReviewRepository.reviewMarks(submissionId)).thenReturn(List.of(reviewMark("3")));
        when(markingService.getRun(submissionId, runId)).thenReturn(run);
        when(markingService.answersForRun(submissionId, runId)).thenReturn(List.of());
        when(choiceRuleService.summarize(eq(examId), eq("rubric"), eq("rubric body"), anyList(), anyList()))
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("3"), bd("5"), List.of(
                        new ChoiceRuleService.ScoredItem("Q1", bd("3"), bd("5"), true, true)), false));
        when(choiceRuleService.questionCounts("Q1", List.of(
                new ChoiceRuleService.ScoredItem("Q1", bd("3"), bd("5"), true, true)))).thenReturn(true);
        when(repository.result(submissionId)).thenReturn(new FinalMarksRepository.FinalResultRecord(
                submissionId.toString(), bd("3"), bd("5"), "faculty", "2026-12-04T10:00:00Z", "rubric body"));
        when(repository.finalMarks(submissionId)).thenReturn(List.of(finalMark("3", true)));
        when(repository.changes(submissionId)).thenReturn(List.of());
        when(rubricService.analyzeRubric("rubric body")).thenReturn(analysis());

        FinalMarksService.FinalResult result = service.approve(submissionId, "faculty");

        assertEquals(bd("3"), result.totalAwarded());
        assertEquals("Q1", result.marks().getFirst().question());
        assertFalse(result.canCorrect());
        assertTrue(result.facultyView());
        verify(repository).insertFinalMarks(submissionId, facultyId, List.of(finalMark("3", true)));
        verify(repository).insertFinalTotal(submissionId, bd("3"), bd("5"), "rubric body", facultyId);
    }

    @Test
    void approvalRefusesMissingRubricOrIncompleteQuestionStructure() {
        when(assignmentRepository.enabledFacultyId("faculty")).thenReturn(facultyId);
        when(facultyReviewRepository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment());
        when(repository.isFinalized(submissionId)).thenReturn(false);
        when(rubricService.getRubric(examId)).thenReturn(rubric(false));
        ResponseStatusException noRubric = assertThrows(ResponseStatusException.class,
                () -> service.approve(submissionId, "faculty"));
        assertEquals(HttpStatus.BAD_REQUEST, noRubric.getStatusCode());

        when(rubricService.getRubric(examId)).thenReturn(new RubricService.RubricView(
                examId, "rubric body", "now", true, List.of("1", "2"), List.of(),
                List.of(new RubricUnit("Q1", bd("5")), new RubricUnit("Q2", bd("5")))));
        when(facultyReviewRepository.reviewMarks(submissionId)).thenReturn(List.of(reviewMark("3")));
        ResponseStatusException missingMarks = assertThrows(ResponseStatusException.class,
                () -> service.approve(submissionId, "faculty"));
        assertEquals(HttpStatus.BAD_REQUEST, missingMarks.getStatusCode());
        verify(repository, never()).insertFinalMarks(eq(submissionId), eq(facultyId), anyList());
    }

    @Test
    void examControllerCorrectionUpdatesFinalMarksTotalAndSharedHistory() {
        var scored = List.of(new ChoiceRuleService.ScoredItem("Q1", bd("4"), bd("5"), true, true));
        when(assignmentRepository.enabledExamControllerId("controller")).thenReturn(controllerId);
        when(repository.lockFinalTotal(submissionId)).thenReturn(new FinalMarksRepository.FinalTotal(
                bd("3"), bd("5"), facultyId, "2026-12-04T10:00:00Z", "rubric body", examId));
        when(repository.lockFinalMark(submissionId, "Q1")).thenReturn(finalMark("3", true));
        when(repository.activeReviewSnapshot(submissionId))
                .thenReturn(new FinalMarksRepository.ReviewSnapshot(runId, examId));
        when(markingService.getRun(submissionId, runId)).thenReturn(run);
        when(markingService.answersForRun(submissionId, runId)).thenReturn(List.of());
        when(repository.finalMarks(submissionId)).thenReturn(List.of(finalMark("4", true)));
        when(choiceRuleService.summarize(eq(examId), eq("rubric"), eq("rubric body"), anyList(), anyList()))
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("4"), bd("5"), scored, false));
        when(choiceRuleService.questionCounts("Q1", scored)).thenReturn(true);
        when(repository.result(submissionId)).thenReturn(new FinalMarksRepository.FinalResultRecord(
                submissionId.toString(), bd("4"), bd("5"), "faculty", "2026-12-04T10:00:00Z", "rubric body"));
        when(repository.changes(submissionId)).thenReturn(List.of(new FinalMarksRepository.MarkChange(
                "Q1", bd("3"), bd("4"), "Checked calculation", "controller", "2026-12-04T10:02:00Z")));
        when(rubricService.analyzeRubric("rubric body")).thenReturn(analysis());

        FinalMarksService.FinalResult result = service.correctMark(
                submissionId, "controller", "Q1", bd("4"), "Checked calculation");

        assertEquals(bd("4"), result.totalAwarded());
        assertEquals("controller", result.history().getFirst().changedBy());
        assertTrue(result.canCorrect());
        assertFalse(result.facultyView());
        verify(repository).updateFinalMark(submissionId, "Q1", bd("4"), controllerId);
        verify(facultyReviewRepository).insertMarkChange(submissionId, "Q1", bd("3"), bd("4"), bd("5"),
                "Checked calculation", controllerId);
        verify(repository).updateFinalTotal(submissionId, bd("4"), bd("5"), controllerId);
    }

    @Test
    void examControllerCorrectionRequiresAReasonBeforeChangingMarks() {
        when(assignmentRepository.enabledExamControllerId("controller")).thenReturn(controllerId);
        when(repository.lockFinalTotal(submissionId)).thenReturn(new FinalMarksRepository.FinalTotal(
                bd("3"), bd("5"), facultyId, "2026-12-04T10:00:00Z", "rubric body", examId));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.correctMark(submissionId, "controller", "Q1", bd("4"), "   "));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).lockFinalMark(submissionId, "Q1");
        verify(repository, never()).updateFinalMark(submissionId, "Q1", bd("4"), controllerId);
        verifyNoInteractions(facultyReviewRepository);
    }

    @Test
    void superAdminCanReadResultButCannotCorrect() {
        when(assignmentRepository.enabledSuperAdminId("admin")).thenReturn(UUID.randomUUID());
        when(repository.isFinalized(submissionId)).thenReturn(true);
        when(repository.result(submissionId)).thenReturn(new FinalMarksRepository.FinalResultRecord(
                submissionId.toString(), bd("3"), bd("5"), "faculty", "2026-12-04T10:00:00Z", "rubric body"));
        when(repository.finalMarks(submissionId)).thenReturn(List.of(finalMark("3", true)));
        when(repository.changes(submissionId)).thenReturn(List.of());
        when(rubricService.analyzeRubric("rubric body")).thenReturn(analysis());

        FinalMarksService.FinalResult result = service.finalResult(submissionId, "admin", "SUPER_ADMIN");

        assertFalse(result.canCorrect());
        assertFalse(result.facultyView());
        assertEquals(bd("3"), result.totalAwarded());
    }

    private FacultyReviewRepository.ReviewAssignment assignment() {
        return new FacultyReviewRepository.ReviewAssignment(UUID.randomUUID(), runId, "now", submissionId, examId);
    }

    private RubricService.RubricView rubric(boolean saved) {
        return new RubricService.RubricView(examId, saved ? "rubric body" : "", "now", saved,
                List.of("1"), List.of(), saved ? units : List.of());
    }

    private RubricAnalysis analysis() {
        return new RubricAnalysis(List.of("1"), List.of(), units);
    }

    private FacultyReviewRepository.ReviewMark reviewMark(String marks) {
        return new FacultyReviewRepository.ReviewMark("Q1", bd(marks), bd("5"), MarkSource.FACULTY);
    }

    private FinalMarksRepository.FinalMark finalMark(String marks, boolean counted) {
        return new FinalMarksRepository.FinalMark("Q1", bd(marks), bd("5"), counted);
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
