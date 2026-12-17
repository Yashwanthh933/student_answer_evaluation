package com.answerscripts.exam;

import java.util.List;
import java.util.UUID;

import com.answerscripts.exam.RollCallRepository.DuplicateStudent;
import com.answerscripts.exam.RollCallRepository.ExamRecord;
import com.answerscripts.exam.RollCallRepository.OutsideStudent;
import com.answerscripts.exam.RollCallRepository.StudentRecord;
import com.answerscripts.exam.RollCallRepository.UnlinkedSubmission;
import com.answerscripts.auth.BranchScopeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RollCallService {

    private final RollCallRepository repository;
    private final RollCallSettings settings;
    private final BranchScopeService branchScopeService;

    @Autowired
    public RollCallService(
            RollCallRepository repository, RollCallSettings settings, BranchScopeService branchScopeService) {
        this.repository = repository;
        this.settings = settings;
        this.branchScopeService = branchScopeService;
    }

    public RollCallService(RollCallRepository repository, RollCallSettings settings) {
        this(repository, settings, null);
    }

    @Transactional(readOnly = true)
    public RollCallView rollCall(UUID examId, int page) {
        return rollCall(examId, page, null);
    }

    public RollCallView rollCall(UUID examId, int page, String username) {
        if (username != null) branchScopeService.requireExamReadAccess(username, examId);
        if (page < 0) throw badRequest("Page must be zero or greater.");
        long offset;
        try {
            offset = Math.multiplyExact((long) page, settings.pageSize());
        } catch (ArithmeticException exception) {
            throw badRequest("Page is too large.");
        }

        ExamRecord exam = repository.exam(examId);
        if (exam == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
        int pageSize = settings.pageSize();
        RollCallPage<StudentView> missing = page(page, pageSize,
                repository.missingCount(exam.branch(), exam.year(), examId),
                repository.missingStudents(exam.branch(), exam.year(), examId, pageSize, offset)
                        .stream().map(RollCallService::studentView).toList());
        RollCallPage<DuplicateView> duplicates = page(page, pageSize, repository.duplicateCount(examId),
                repository.duplicates(examId, pageSize, offset).stream().map(RollCallService::duplicateView).toList());
        RollCallPage<UnlinkedView> unlinked = page(page, pageSize, repository.unlinkedCount(examId),
                repository.unlinkedSubmissions(examId, pageSize, offset).stream()
                        .map(item -> new UnlinkedView(item.submissionId(), item.submittedAt())).toList());
        RollCallPage<OutsideView> outside = page(page, pageSize,
                repository.outsideCount(examId, exam.branch(), exam.year()),
                repository.outsideStudents(examId, exam.branch(), exam.year(), pageSize, offset).stream()
                        .map(RollCallService::outsideView).toList());

        return new RollCallView(exam.id(), exam.name(), exam.branch(), exam.year(),
                repository.expectedCount(exam.branch(), exam.year()), repository.receivedCount(examId),
                missing, duplicates, unlinked, outside);
    }

    @Transactional(readOnly = true)
    public StudentView studentForExam(UUID examId, UUID studentId) {
        return studentForExam(examId, studentId, null);
    }

    public StudentView studentForExam(UUID examId, UUID studentId, String username) {
        if (username != null) branchScopeService.requireExamReadAccess(username, examId);
        if (repository.exam(examId) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
        }
        StudentRecord student = repository.studentForExam(examId, studentId);
        if (student == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student is not part of this exam's roll call.");
        }
        return studentView(student);
    }

    private static <T> RollCallPage<T> page(int page, int pageSize, long totalCount, List<T> items) {
        return new RollCallPage<>(page, pageSize, totalCount, items);
    }

    private static StudentView studentView(StudentRecord student) {
        return new StudentView(student.id(), student.rollNumber(), student.name(), student.branch(),
                student.yearOfStudy(), student.section());
    }

    private static DuplicateView duplicateView(DuplicateStudent duplicate) {
        return new DuplicateView(studentView(duplicate.student()), duplicate.submissionCount(),
                duplicate.firstSubmissionId(), duplicate.secondSubmissionId());
    }

    private static OutsideView outsideView(OutsideStudent outside) {
        return new OutsideView(studentView(outside.student()), outside.submissionCount(), outside.firstSubmissionId());
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public record RollCallView(UUID examId, String examName, String branch, int year,
                               long expectedCount, long receivedCount,
                               RollCallPage<StudentView> missingStudents,
                               RollCallPage<DuplicateView> duplicates,
                               RollCallPage<UnlinkedView> unlinkedSubmissions,
                               RollCallPage<OutsideView> outsideStudents) {}

    public record RollCallPage<T>(int page, int pageSize, long totalCount, List<T> items) {}

    public record StudentView(UUID id, String rollNumber, String name, String branch,
                              Integer yearOfStudy, String section) {}

    public record DuplicateView(StudentView student, long submissionCount,
                                UUID firstSubmissionId, UUID secondSubmissionId) {}

    public record UnlinkedView(UUID submissionId, String submittedAt) {}

    public record OutsideView(StudentView student, long submissionCount, UUID firstSubmissionId) {}
}
