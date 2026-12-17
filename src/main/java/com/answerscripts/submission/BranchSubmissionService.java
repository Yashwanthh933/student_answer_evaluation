package com.answerscripts.submission;

import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.exam.ExamService;
import com.answerscripts.exam.RollCallSettings;
import com.answerscripts.exam.RollCallService;
import com.answerscripts.processing.ProcessingJobType;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BranchSubmissionService {

    private final JdbcTemplate jdbcTemplate;
    private final BranchScopeService branchScopeService;
    private final ExamService examService;
    private final SubmissionBrowseService browseService;
    private final RollCallService rollCallService;
    private final RollCallSettings settings;

    public BranchSubmissionService(
            JdbcTemplate jdbcTemplate,
            BranchScopeService branchScopeService,
            ExamService examService,
            SubmissionBrowseService browseService,
            RollCallService rollCallService,
            RollCallSettings settings) {
        this.jdbcTemplate = jdbcTemplate;
        this.branchScopeService = branchScopeService;
        this.examService = examService;
        this.browseService = browseService;
        this.rollCallService = rollCallService;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public List<ExamOption> exams(String username, int year) {
        requireBranch(username);
        return examService.listExams(username, year).stream()
                .map(exam -> new ExamOption(exam.id(), exam.name(), exam.subjectName(), exam.courseCode(),
                        exam.year(), exam.semester(), exam.examDate(), exam.status()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ExamSubmissions submissions(String username, UUID examId, int page) {
        if (page < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be zero or greater.");
        String branch = requireBranch(username);
        branchScopeService.requireExamAccess(username, examId);
        ExamService.ExamView exam = examService.listExams(username, null).stream()
                .filter(value -> value.id().equals(examId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found."));
        long offset;
        try {
            offset = Math.multiplyExact((long) page, settings.pageSize());
        } catch (ArithmeticException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page is too large.");
        }
        List<SubmissionBrowseService.SubmissionListItem> items = browseService.list(
                null, examId, null, branch, exam.year(), null, null, null, null, settings.pageSize(), offset);
        RollCallService.RollCallView rollCall = rollCallService.rollCall(examId, 0, username);
        long submitted = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM answer_submissions WHERE exam_id = ?", Long.class, examId);
        List<SubmissionView> submissions = items.stream().map(item -> {
            boolean sameBranchStudent = branch.equalsIgnoreCase(item.studentBranch() == null ? "" : item.studentBranch());
            return new SubmissionView(item.submissionId(), item.examName(), item.subjectName(), item.year(),
                    item.scannerName(), item.pageCount(), item.submittedAt().toString(), item.status(),
                    sameBranchStudent ? item.studentRollNumber() : null,
                    item.processingStage(), item.processingState(), item.processingJobType());
        }).toList();
        return new ExamSubmissions(branch, exam.id(), exam.name(), exam.year(),
                rollCall.expectedCount(), submitted, rollCall.missingStudents().totalCount(),
                rollCall.unlinkedSubmissions().totalCount(), page, settings.pageSize(), submitted, submissions);
    }

    private String requireBranch(String username) {
        String branch = branchScopeService.branchForController(username);
        if (branch == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "This page requires a Branch Examination Controller account.");
        return branch;
    }

    public record ExamOption(UUID id, String name, String subjectName, String courseCode,
                             int year, Integer semester, String examDate, String status) {}

    public record SubmissionView(UUID submissionId, String examName, String subjectName, int year,
                                 String scannerName, int pageCount, String submittedAt, String submissionStatus,
                                 String studentRollNumber, SubmissionProcessingStage processingStage,
                                 SubmissionProcessingState processingState, ProcessingJobType processingJobType) {}

    public record ExamSubmissions(String branch, UUID examId, String examName, int year,
                                  long expectedStudents, long scriptsSubmitted, long missingStudents,
                                  long unlinkedScripts, int page, int pageSize, long totalSubmissions,
                                  List<SubmissionView> submissions) {}
}
