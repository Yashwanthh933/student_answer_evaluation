package com.answerscripts.review;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.answerscripts.review.ReviewAssignmentRepository.ActiveAssignment;
import com.answerscripts.review.ReviewAssignmentRepository.AssignmentRecord;
import com.answerscripts.review.ReviewAssignmentRepository.FacultyRecord;
import com.answerscripts.review.ReviewAssignmentRepository.MyReviewRecord;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ReviewAssignmentService {

    private final ReviewAssignmentRepository repository;
    private final ReviewSettings settings;

    public ReviewAssignmentService(ReviewAssignmentRepository repository, ReviewSettings settings) {
        this.repository = repository;
        this.settings = settings;
    }

    public AssignmentOverview assignmentOverview(UUID examId, int page) {
        requirePage(page);
        if (!repository.examExists(examId)) throw notFound("Exam not found.");
        long totalAssignments = repository.countActiveAssignments(examId);
        ReviewPage<AssignmentView> assignments = page(
                page, totalAssignments, repository.activeAssignments(examId, settings.pageSize(), offset(page))
                        .stream().map(ReviewAssignmentService::assignmentView).toList());
        return new AssignmentOverview(examId, repository.examName(examId), repository.enabledFaculty().stream()
                .map(faculty -> new FacultyOption(faculty.id(), faculty.username(), faculty.displayName())).toList(),
                repository.countAssignableSubmissions(examId), assignments);
    }

    @Transactional
    public DistributionResult distribute(UUID examId, List<UUID> selectedFacultyIds, String actorUsername) {
        List<UUID> facultyIds = validateFacultySelection(selectedFacultyIds);
        // Serialize distribution requests for one exam; the partial unique index is the final duplicate guard.
        lockExam(examId);
        UUID actorId = requireExamController(actorUsername);
        Set<UUID> enabledFaculty = new HashSet<>(repository.lockEnabledFacultyIds(facultyIds));
        if (!enabledFaculty.equals(new HashSet<>(facultyIds))) {
            throw badRequest("Select only enabled faculty accounts.");
        }

        List<UUID> submissions = repository.lockAssignableSubmissions(examId);
        for (int index = 0; index < submissions.size(); index++) {
            repository.insertAssignment(submissions.get(index), facultyIds.get(index % facultyIds.size()), actorId);
        }
        return new DistributionResult(submissions.size());
    }

    @Transactional
    public AssignmentView reassign(
            UUID examId, UUID submissionId, UUID facultyId, String actorUsername) {
        if (facultyId == null) throw badRequest("Choose a faculty member.");
        lockExam(examId);
        UUID actorId = requireExamController(actorUsername);
        if (!repository.lockSubmissionInExam(submissionId, examId)) {
            throw notFound("Submission not found for this exam.");
        }
        ActiveAssignment current = repository.lockActiveAssignment(submissionId);
        if (current == null) throw conflict("This submission has no active review assignment.");
        Set<UUID> enabledFaculty = new HashSet<>(repository.lockEnabledFacultyIds(List.of(facultyId)));
        if (!enabledFaculty.contains(facultyId)) throw badRequest("Choose an enabled faculty account.");
        if (current.facultyId().equals(facultyId)) throw badRequest("Choose a different faculty member.");
        if (!repository.deactivateAssignment(current.id())) {
            throw conflict("The review assignment changed. Reload and try again.");
        }
        repository.insertReassignment(submissionId, facultyId, actorId, current.id());
        AssignmentRecord updated = repository.activeAssignment(submissionId);
        if (updated == null) throw conflict("The reassigned script could not be loaded.");
        return assignmentView(updated);
    }

    public ReviewPage<MyReviewItem> myReviews(String facultyUsername, int page) {
        requirePage(page);
        UUID facultyId = repository.enabledFacultyId(facultyUsername);
        if (facultyId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                "The signed-in faculty account is unavailable.");
        long totalItems = repository.countMyReviews(facultyId);
        return page(page, totalItems, repository.myReviews(facultyId, settings.pageSize(), offset(page)).stream()
                .map(row -> new MyReviewItem(row.submissionNumber(), row.examName(), row.subjectName(), row.status()))
                .toList());
    }

    private List<UUID> validateFacultySelection(List<UUID> facultyIds) {
        if (facultyIds == null || facultyIds.isEmpty() || facultyIds.stream().anyMatch(id -> id == null)) {
            throw badRequest("Select at least one enabled faculty member.");
        }
        if (new HashSet<>(facultyIds).size() != facultyIds.size()) {
            throw badRequest("Each faculty member may be selected only once.");
        }
        return List.copyOf(facultyIds);
    }

    private UUID requireExamController(String username) {
        UUID actorId = repository.enabledExamControllerId(username);
        if (actorId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                "The signed-in Exam Controller account is unavailable.");
        return actorId;
    }

    private void lockExam(UUID examId) {
        if (!repository.lockExam(examId)) throw notFound("Exam not found.");
    }

    private void requirePage(int page) {
        if (page < 0) throw badRequest("Page must be zero or greater.");
    }

    private long offset(int page) {
        return (long) page * settings.pageSize();
    }

    private <T> ReviewPage<T> page(int page, long totalItems, List<T> items) {
        int totalPages = totalItems == 0 ? 0 : (int) ((totalItems + settings.pageSize() - 1) / settings.pageSize());
        return new ReviewPage<>(page, settings.pageSize(), totalItems, totalPages, items);
    }

    private static AssignmentView assignmentView(AssignmentRecord record) {
        return new AssignmentView(record.submissionId(), record.facultyId(), record.facultyUsername(),
                record.facultyDisplayName(), record.assignedAt(), record.status());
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

    public record FacultyOption(UUID id, String username, String displayName) {}

    public record AssignmentView(UUID submissionId, UUID facultyId, String facultyUsername,
                                 String facultyDisplayName, String assignedAt, ReviewStatus status) {}

    public record MyReviewItem(String submissionNumber, String examName, String subjectName, ReviewStatus status) {}

    public record AssignmentOverview(UUID examId, String examName, List<FacultyOption> faculty,
                                     long unassignedMarkedSubmissions,
                                     ReviewPage<AssignmentView> activeAssignments) {}

    public record DistributionResult(int assignedCount) {}

    public record ReviewPage<T>(int page, int pageSize, long totalItems, int totalPages, List<T> items) {}
}
