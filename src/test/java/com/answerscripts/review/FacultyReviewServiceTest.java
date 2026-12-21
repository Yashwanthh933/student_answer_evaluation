package com.answerscripts.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import com.answerscripts.review.FacultyReviewRepository.InitialReviewMark;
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
    @Mock private MarkingService markingService;
    @Mock private ChoiceRuleService choiceRuleService;
    @Mock private com.answerscripts.storage.FileStorage fileStorage;

    private FacultyReviewService service;
    private RubricService rubricService;
    private final UUID submissionId = UUID.randomUUID();
    private final UUID facultyId = UUID.randomUUID();
    private final UUID examId = UUID.randomUUID();
    private final UUID runId = UUID.randomUUID();
    private final MarkingRunView run = run();

    @BeforeEach
    void setUp() {
        rubricService = new RubricService(org.mockito.Mockito.mock(org.springframework.jdbc.core.JdbcTemplate.class));
        service = new FacultyReviewService(assignmentRepository, repository, finalMarksRepository, markingService,
                choiceRuleService, rubricService, fileStorage);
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
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("2"), bd("5"), List.of()));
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
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("3"), bd("5"), List.of()));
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
    void markChangeRequiresReasonAndCannotExceedMaximum() {
        UUID originalRunId = UUID.randomUUID();
        when(assignmentRepository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.lockActiveAssignment(submissionId, facultyId)).thenReturn(assignment(originalRunId));

        ResponseStatusException missingReason = assertThrows(ResponseStatusException.class,
                () -> service.changeMark(submissionId, "faculty-a", "Q1", bd("3"), "  "));
        assertEquals(HttpStatus.BAD_REQUEST, missingReason.getStatusCode());
        verify(repository, never()).lockReviewMark(submissionId, "Q1");

        when(repository.lockReviewMark(submissionId, "Q1")).thenReturn(mark("Q1", "2", "AI"));
        ResponseStatusException aboveMaximum = assertThrows(ResponseStatusException.class,
                () -> service.changeMark(submissionId, "faculty-a", "Q1", bd("6"), "Rechecked work"));
        assertEquals(HttpStatus.BAD_REQUEST, aboveMaximum.getStatusCode());
        verify(repository, never()).updateReviewMark(submissionId, "Q1", bd("6"), facultyId);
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
                .thenReturn(new ChoiceRuleService.MarkingTotal(bd("4"), bd("5"), List.of()));
        when(repository.hasNewerSuccessfulRun(submissionId, originalRunId)).thenReturn(false);

        FacultyReviewService.ReviewDetail detail = service.changeMark(
                submissionId, "faculty-a", "Q1", bd("4"), "Rechecked the final step");

        assertEquals(bd("4"), detail.totalAwarded());
        verify(repository).updateReviewMark(submissionId, "Q1", bd("4"), facultyId);
        verify(repository).insertMarkChange(submissionId, "Q1", bd("2"), bd("4"), bd("5"),
                "Rechecked the final step", facultyId);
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
        verify(repository, never()).updateReviewMark(submissionId, "Q1", bd("3"), facultyId);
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
}
