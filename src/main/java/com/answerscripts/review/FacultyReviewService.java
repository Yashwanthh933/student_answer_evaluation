package com.answerscripts.review;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.answerscripts.marking.ChoiceRuleService;
import com.answerscripts.marking.MarkingService;
import com.answerscripts.marking.MarkingService.MarkingRunView;
import com.answerscripts.marking.MarkingService.MarkRow;
import com.answerscripts.review.FacultyReviewRepository.ReviewAssignment;
import com.answerscripts.review.FacultyReviewRepository.ReviewMark;
import com.answerscripts.review.FacultyReviewRepository.StoredPage;
import com.answerscripts.storage.FileStorage;
import com.answerscripts.transcription.TranscriptionService.Answer;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FacultyReviewService {

    private static final int MAX_REASON_LENGTH = 500;

    private final ReviewAssignmentRepository assignmentRepository;
    private final FacultyReviewRepository repository;
    private final FinalMarksRepository finalMarksRepository;
    private final MarkingService markingService;
    private final ChoiceRuleService choiceRuleService;
    private final FileStorage fileStorage;

    public FacultyReviewService(
            ReviewAssignmentRepository assignmentRepository,
            FacultyReviewRepository repository,
            FinalMarksRepository finalMarksRepository,
            MarkingService markingService,
            ChoiceRuleService choiceRuleService,
            FileStorage fileStorage) {
        this.assignmentRepository = assignmentRepository;
        this.repository = repository;
        this.finalMarksRepository = finalMarksRepository;
        this.markingService = markingService;
        this.choiceRuleService = choiceRuleService;
        this.fileStorage = fileStorage;
    }

    @Transactional
    public ReviewDetail openReview(UUID submissionId, String facultyUsername) {
        UUID facultyId = requireFaculty(facultyUsername);
        ReviewAssignment assignment = requireAssignment(submissionId, facultyId);

        if (assignment.initialMarkingRunId() == null) {
            UUID latestRunId = repository.latestSuccessfulMarkingRun(submissionId);
            if (latestRunId == null) {
                throw conflict("This script has no successful AI marking result to review.");
            }
            MarkingRunView latestRun = markingService.getRun(submissionId, latestRunId);
            if (!latestRun.succeeded()) {
                throw conflict("The latest successful AI marking result is unavailable.");
            }
            repository.insertInitialMarks(submissionId, facultyId, latestRun.marks());
            if (!repository.setInitialMarkingRun(assignment.id(), latestRunId)) {
                throw conflict("The review assignment changed. Reload and try again.");
            }
            assignment = assignment.withInitialMarkingRunId(latestRunId);
        }

        MarkingRunView run = markingService.getRun(submissionId, assignment.initialMarkingRunId());
        return reviewDetail(assignment, run, finalMarksRepository.isFinalized(submissionId)
                ? ReviewStatus.FINALIZED : ReviewStatus.IN_REVIEW);
    }

    @Transactional
    public ReviewDetail changeMark(UUID submissionId, String facultyUsername, String questionLabel,
                                   BigDecimal newMarks, String reason) {
        UUID facultyId = requireFaculty(facultyUsername);
        ReviewAssignment assignment = requireAssignment(submissionId, facultyId);
        if (assignment.initialMarkingRunId() == null) {
            throw conflict("Open this script before changing marks.");
        }
        if (finalMarksRepository.isFinalized(submissionId)) {
            throw conflict("Final marks have been approved and can no longer be changed by Faculty.");
        }
        String cleanQuestion = questionLabel == null ? "" : questionLabel.trim();
        if (cleanQuestion.isEmpty()) throw badRequest("A question label is required.");
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.isEmpty()) throw badRequest("Enter a short reason for the mark change.");
        if (cleanReason.length() > MAX_REASON_LENGTH) {
            throw badRequest("The reason must be 500 characters or fewer.");
        }
        if (newMarks == null || newMarks.compareTo(BigDecimal.ZERO) < 0) {
            throw badRequest("Marks must be zero or greater.");
        }

        ReviewMark current = repository.lockReviewMark(submissionId, cleanQuestion);
        if (current == null) throw notFound("Question mark not found.");
        if (newMarks.compareTo(current.maximumMarks()) > 0) {
            throw badRequest("Marks cannot be greater than the question maximum of "
                    + current.maximumMarks().toPlainString() + ".");
        }
        repository.updateReviewMark(submissionId, current.questionLabel(), newMarks, facultyId);
        repository.insertMarkChange(submissionId, current.questionLabel(), current.currentMarks(),
                newMarks, current.maximumMarks(), cleanReason, facultyId);

        MarkingRunView run = markingService.getRun(submissionId, assignment.initialMarkingRunId());
        return reviewDetail(assignment, run, ReviewStatus.IN_REVIEW);
    }

    @Transactional
    public PageImage pageImage(UUID submissionId, int pageNumber, String facultyUsername) {
        UUID facultyId = requireFaculty(facultyUsername);
        requireAssignment(submissionId, facultyId);
        StoredPage page = repository.page(submissionId, pageNumber);
        if (page == null) throw notFound("Submission page not found.");
        try {
            return new PageImage(page.contentType(), fileStorage.load(page.storedFilename()));
        } catch (NoSuchFileException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Stored page image not found.", exception);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read the stored page image.", exception);
        }
    }

    private ReviewDetail reviewDetail(ReviewAssignment assignment, MarkingRunView run, ReviewStatus status) {
        if (!run.succeeded()) throw conflict("The saved AI marking result is unavailable.");
        Map<String, ReviewMark> savedMarks = new LinkedHashMap<>();
        for (ReviewMark mark : repository.reviewMarks(assignment.submissionId())) {
            savedMarks.put(mark.questionLabel(), mark);
        }

        List<MarkRow> currentRows = new ArrayList<>();
        for (MarkRow aiMark : run.marks()) {
            ReviewMark saved = savedMarks.get(aiMark.q());
            if (saved == null) throw conflict("The saved review marks could not be loaded.");
            currentRows.add(new MarkRow(aiMark.q(), aiMark.maxMarks(), saved.currentMarks(), aiMark.explanation()));
        }

        List<Answer> answers = markingService.answersForRun(assignment.submissionId(), run.id());
        ChoiceRuleService.MarkingTotal total = choiceRuleService.summarize(
                assignment.examId(), run.runType(), run.rubricText(), currentRows, answers);

        List<ReviewQuestion> questions = new ArrayList<>();
        for (MarkRow aiMark : run.marks()) {
            ReviewMark saved = savedMarks.get(aiMark.q());
            String answerText = answerText(aiMark.q(), answers);
            questions.add(new ReviewQuestion(aiMark.q(), answerText, aiMark.marksAwarded(), aiMark.explanation(),
                    saved.currentMarks(), saved.maximumMarks(), saved.source(),
                    choiceRuleService.questionCounts(aiMark.q(), total.items())));
        }

        List<ReviewPage> pages = repository.pages(assignment.submissionId()).stream()
                .map(page -> new ReviewPage(page.pageNumber(), "/api/my-reviews/" + assignment.submissionId()
                        + "/pages/" + page.pageNumber() + "/image"))
                .toList();
        boolean newerResult = repository.hasNewerSuccessfulRun(assignment.submissionId(), run.id());
        return new ReviewDetail(assignment.submissionId().toString(), pages, List.copyOf(questions),
                total.awarded(), total.maximum(), newerResult, status);
    }

    private String answerText(String questionLabel, List<Answer> answers) {
        return answers.stream()
                .filter(answer -> choiceRuleService.labelCovers(questionLabel, answer.q())
                        || choiceRuleService.labelCovers(answer.q(), questionLabel))
                .map(Answer::text)
                .filter(text -> !text.isBlank())
                .reduce((first, next) -> first + "\n" + next)
                .orElse("");
    }

    private UUID requireFaculty(String username) {
        UUID facultyId = assignmentRepository.enabledFacultyId(username);
        if (facultyId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The signed-in faculty account is unavailable.");
        }
        return facultyId;
    }

    private ReviewAssignment requireAssignment(UUID submissionId, UUID facultyId) {
        ReviewAssignment assignment = repository.lockActiveAssignment(submissionId, facultyId);
        if (assignment == null) throw notFound("This script is not assigned to you.");
        return assignment;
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

    public record ReviewDetail(String submissionNumber, List<ReviewPage> pages, List<ReviewQuestion> questions,
                               BigDecimal totalAwarded, BigDecimal totalMaximum, boolean newerAiResultExists,
                               ReviewStatus status) {}

    public record ReviewPage(int pageNumber, String imageUrl) {}

    public record ReviewQuestion(String question, String transcribedText, BigDecimal aiMarks, String explanation,
                                 BigDecimal currentMarks, BigDecimal maximumMarks, MarkSource source,
                                 boolean countedUnderChoiceRules) {}

    public record PageImage(String contentType, Resource resource) {}
}
