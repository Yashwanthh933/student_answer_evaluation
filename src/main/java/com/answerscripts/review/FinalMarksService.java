package com.answerscripts.review;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.answerscripts.marking.ChoiceRuleService;
import com.answerscripts.marking.MarkingService;
import com.answerscripts.marking.MarkingService.MarkingRunView;
import com.answerscripts.marking.MarkingService.MarkRow;
import com.answerscripts.rubric.RubricService;
import com.answerscripts.rubric.RubricService.RubricUnit;
import com.answerscripts.review.FacultyReviewRepository.ReviewAssignment;
import com.answerscripts.review.FacultyReviewRepository.ReviewMark;
import com.answerscripts.review.FinalMarksRepository.FinalMark;
import com.answerscripts.review.FinalMarksRepository.FinalResultRecord;
import com.answerscripts.review.FinalMarksRepository.FinalTotal;
import com.answerscripts.review.FinalMarksRepository.ReviewSnapshot;
import com.answerscripts.transcription.TranscriptionService.Answer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FinalMarksService {

    private static final String FACULTY = "FACULTY";
    private static final String EXAM_CONTROLLER = "EXAM_CONTROLLER";
    private static final String SUPER_ADMIN = "SUPER_ADMIN";
    private static final int MAX_REASON_LENGTH = 500;

    private final ReviewAssignmentRepository assignmentRepository;
    private final FacultyReviewRepository facultyReviewRepository;
    private final FinalMarksRepository repository;
    private final MarkingService markingService;
    private final ChoiceRuleService choiceRuleService;
    private final RubricService rubricService;

    public FinalMarksService(
            ReviewAssignmentRepository assignmentRepository,
            FacultyReviewRepository facultyReviewRepository,
            FinalMarksRepository repository,
            MarkingService markingService,
            ChoiceRuleService choiceRuleService,
            RubricService rubricService) {
        this.assignmentRepository = assignmentRepository;
        this.facultyReviewRepository = facultyReviewRepository;
        this.repository = repository;
        this.markingService = markingService;
        this.choiceRuleService = choiceRuleService;
        this.rubricService = rubricService;
    }

    @Transactional
    public FinalResult approve(UUID submissionId, String facultyUsername) {
        UUID facultyId = assignmentRepository.enabledFacultyId(facultyUsername);
        if (facultyId == null) throw unauthorized("The signed-in faculty account is unavailable.");
        ReviewAssignment assignment = facultyReviewRepository.lockActiveAssignment(submissionId, facultyId);
        if (assignment == null) throw notFound("This script is not assigned to you.");
        if (assignment.initialMarkingRunId() == null) {
            throw conflict("Open this script before approving final marks.");
        }
        if (repository.isFinalized(submissionId)) throw conflict("Final marks have already been approved.");

        var rubric = rubricService.getRubric(assignment.examId());
        if (!rubric.saved() || rubric.rubricText().isBlank()) {
            throw badRequest("Final marks cannot be approved because this exam has no rubric.");
        }
        List<RubricUnit> units = rubric.markingStructure();
        if (units.isEmpty()) throw badRequest("Final marks cannot be approved because the rubric has no questions.");

        Map<String, ReviewMark> savedMarks = reviewMarksByLabel(submissionId);
        List<FinalMark> finalMarks = new ArrayList<>();
        List<MarkRow> markRows = new ArrayList<>();
        for (RubricUnit unit : units) {
            ReviewMark saved = savedMarks.get(labelKey(unit.label()));
            if (saved == null) {
                throw badRequest("Final marks cannot be approved because marks are missing for "
                        + unit.label() + ".");
            }
            if (saved.currentMarks().compareTo(unit.maximumMarks()) > 0) {
                throw badRequest("The saved mark for " + unit.label() + " is above its rubric maximum.");
            }
            markRows.add(new MarkRow(unit.label(), unit.maximumMarks(), saved.currentMarks(), ""));
            finalMarks.add(new FinalMark(saved.questionLabel(), saved.currentMarks(), unit.maximumMarks(), false));
        }

        MarkingRunView run = markingService.getRun(submissionId, assignment.initialMarkingRunId());
        List<Answer> answers = markingService.answersForRun(submissionId, run.id());
        ChoiceRuleService.MarkingTotal total = choiceRuleService.summarize(
                assignment.examId(), "rubric", rubric.rubricText(), markRows, answers);
        List<FinalMark> countedMarks = finalMarks.stream()
                .map(mark -> new FinalMark(mark.question(), mark.marks(), mark.maximumMarks(),
                        choiceRuleService.questionCounts(mark.question(), total.items())))
                .toList();

        repository.insertFinalMarks(submissionId, facultyId, countedMarks);
        repository.insertFinalTotal(submissionId, total.awarded(), total.maximum(), rubric.rubricText(), facultyId);
        return result(submissionId, FACULTY);
    }

    @Transactional
    public FinalResult finalResult(UUID submissionId, String username, String role) {
        requireResultAccess(submissionId, username, role);
        if (!repository.isFinalized(submissionId)) throw notFound("Final marks have not been approved.");
        return result(submissionId, role);
    }

    @Transactional
    public FinalResult correctMark(UUID submissionId, String controllerUsername, String questionLabel,
                                   BigDecimal newMarks, String reason) {
        UUID controllerId = assignmentRepository.enabledExamControllerId(controllerUsername);
        if (controllerId == null) throw unauthorized("The signed-in Exam Controller account is unavailable.");
        FinalTotal approved = repository.lockFinalTotal(submissionId);
        if (approved == null) throw conflict("Final marks must be approved before a correction can be made.");

        String question = questionLabel == null ? "" : questionLabel.trim();
        if (question.isEmpty()) throw badRequest("A question label is required.");
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.isEmpty()) throw badRequest("Enter a short reason for the correction.");
        if (cleanReason.length() > MAX_REASON_LENGTH) {
            throw badRequest("The reason must be 500 characters or fewer.");
        }
        if (newMarks == null || newMarks.compareTo(BigDecimal.ZERO) < 0) {
            throw badRequest("Marks must be zero or greater.");
        }

        FinalMark current = repository.lockFinalMark(submissionId, question);
        if (current == null) throw notFound("Final question mark not found.");
        if (newMarks.compareTo(current.maximumMarks()) > 0) {
            throw badRequest("Marks cannot be greater than the question maximum of "
                    + current.maximumMarks().toPlainString() + ".");
        }

        ReviewSnapshot snapshot = repository.activeReviewSnapshot(submissionId);
        if (snapshot == null || snapshot.markingRunId() == null) {
            throw conflict("The approved review snapshot is unavailable.");
        }
        MarkingRunView run = markingService.getRun(submissionId, snapshot.markingRunId());
        List<Answer> answers = markingService.answersForRun(submissionId, run.id());

        repository.updateFinalMark(submissionId, question, newMarks, controllerId);
        facultyReviewRepository.insertMarkChange(submissionId, question, current.marks(), newMarks,
                current.maximumMarks(), cleanReason, controllerId);

        List<FinalMark> finalMarks = repository.finalMarks(submissionId);
        List<MarkRow> markRows = finalMarks.stream()
                .map(mark -> new MarkRow(mark.question(), mark.maximumMarks(), mark.marks(), ""))
                .toList();
        ChoiceRuleService.MarkingTotal total = choiceRuleService.summarize(
                approved.examId(), "rubric", approved.rubricText(), markRows, answers);
        for (FinalMark mark : finalMarks) {
            repository.updateCounted(submissionId, mark.question(),
                    choiceRuleService.questionCounts(mark.question(), total.items()));
        }
        repository.updateFinalTotal(submissionId, total.awarded(), total.maximum(), controllerId);
        return result(submissionId, EXAM_CONTROLLER);
    }

    private void requireResultAccess(UUID submissionId, String username, String role) {
        if (FACULTY.equals(role)) {
            UUID facultyId = assignmentRepository.enabledFacultyId(username);
            if (facultyId == null) throw unauthorized("The signed-in faculty account is unavailable.");
            if (facultyReviewRepository.lockActiveAssignment(submissionId, facultyId) == null) {
                throw notFound("This script is not assigned to you.");
            }
            return;
        }
        UUID userId = EXAM_CONTROLLER.equals(role) ? assignmentRepository.enabledExamControllerId(username)
                : SUPER_ADMIN.equals(role) ? assignmentRepository.enabledSuperAdminId(username) : null;
        if (userId == null) throw unauthorized("The signed-in account is unavailable.");
    }

    private FinalResult result(UUID submissionId, String role) {
        FinalResultRecord record = repository.result(submissionId);
        if (record == null) throw notFound("Final marks have not been approved.");
        Map<String, FinalMark> marksByLabel = new HashMap<>();
        for (FinalMark mark : repository.finalMarks(submissionId)) {
            marksByLabel.put(labelKey(mark.question()), mark);
        }
        List<FinalMarkView> marks = rubricService.analyzeRubric(record.rubricText()).units().stream()
                .map(unit -> marksByLabel.get(labelKey(unit.label())))
                .filter(java.util.Objects::nonNull)
                .map(mark -> new FinalMarkView(mark.question(), mark.marks(), mark.maximumMarks(), mark.counted()))
                .toList();
        List<MarkChangeView> changes = repository.changes(submissionId).stream()
                .map(change -> new MarkChangeView(change.question(), change.oldMarks(), change.newMarks(),
                        change.reason(), change.changedBy(), change.changedAt()))
                .toList();
        return new FinalResult(record.submissionNumber(), marks, record.total(), record.maximum(),
                record.approvedBy(), record.approvedAt(), changes, EXAM_CONTROLLER.equals(role), FACULTY.equals(role));
    }

    private Map<String, ReviewMark> reviewMarksByLabel(UUID submissionId) {
        Map<String, ReviewMark> savedMarks = new HashMap<>();
        for (ReviewMark mark : facultyReviewRepository.reviewMarks(submissionId)) {
            String key = labelKey(mark.questionLabel());
            if (savedMarks.putIfAbsent(key, mark) != null) {
                throw badRequest("The review contains duplicate marks for " + mark.questionLabel() + ".");
            }
        }
        return savedMarks;
    }

    private String labelKey(String label) {
        return label.trim().toUpperCase(java.util.Locale.ROOT).replaceFirst("^Q", "");
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException unauthorized(String message) {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, message);
    }

    public record FinalResult(String submissionNumber, List<FinalMarkView> marks, BigDecimal totalAwarded,
                              BigDecimal totalMaximum, String approvedBy, String approvedAt,
                              List<MarkChangeView> history, boolean canCorrect, boolean facultyView) {}

    public record FinalMarkView(String question, BigDecimal marks, BigDecimal maximumMarks, boolean counted) {}

    public record MarkChangeView(String question, BigDecimal oldMarks, BigDecimal newMarks,
                                 String reason, String changedBy, String changedAt) {}
}
