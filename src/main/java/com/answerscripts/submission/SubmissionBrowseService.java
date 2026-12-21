package com.answerscripts.submission;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.answerscripts.processing.ProcessingJobType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class SubmissionBrowseService {

    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 200;

    private final JdbcTemplate jdbcTemplate;

    public SubmissionBrowseService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<SubmissionListItem> list(
            String scannerUsername, UUID examId, String subject, String branch, Integer year, Integer semester,
            String section, String rollNumberPrefix, String identityStatus) {
        return listPage(scannerUsername, examId, subject, branch, year, semester, section, rollNumberPrefix,
                identityStatus, 0, DEFAULT_PAGE_SIZE).submissions();
    }

    public List<SubmissionListItem> list(
            String scannerUsername, UUID examId, String subject, String branch, Integer year, Integer semester,
            String section, String rollNumberPrefix, String identityStatus, Integer limit, long offset) {
        int pageSize = limit == null ? DEFAULT_PAGE_SIZE : limit;
        validatePageSize(pageSize);
        if (offset < 0) throw badRequest("Submission page is invalid.");
        return query(scannerUsername, examId, subject, branch, year, semester, section, rollNumberPrefix,
                identityStatus, pageSize, offset);
    }

    public SubmissionPage listPage(
            String scannerUsername, UUID examId, String subject, String branch, Integer year, Integer semester,
            String section, String rollNumberPrefix, String identityStatus, int page, int size) {
        if (page < 0) throw badRequest("Page must be zero or greater.");
        validatePageSize(size);

        long offset;
        try {
            offset = Math.multiplyExact((long) page, size);
        } catch (ArithmeticException exception) {
            throw badRequest("Submission page is too large.");
        }

        List<SubmissionListItem> fetched = query(scannerUsername, examId, subject, branch, year, semester,
                section, rollNumberPrefix, identityStatus, size + 1, offset);
        boolean hasNext = fetched.size() > size;
        List<SubmissionListItem> submissions = hasNext ? List.copyOf(fetched.subList(0, size)) : fetched;
        return new SubmissionPage(page, size, hasNext, submissions);
    }

    private List<SubmissionListItem> query(
            String scannerUsername, UUID examId, String subject, String branch, Integer year, Integer semester,
            String section, String rollNumberPrefix, String identityStatus, int limit, long offset) {
        String normalizedPrefix = rollNumberPrefix == null
                ? "" : rollNumberPrefix.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (normalizedPrefix.length() > 120) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Roll-number prefix is too long.");
        }
        StringBuilder sql = new StringBuilder("""
                SELECT s.id AS submission_id, e.id AS exam_id, e.name AS exam_name,
                       e.subject_name, e.branch, e.year, e.semester, scanner.display_name AS scanner_name,
                       scanner.username AS scanner_username,
                       student.roll_number, student.branch AS student_branch,
                       student.year_of_study AS student_year, student.section AS student_section,
                       s.branch_year_mismatch, s.duplicate_for_exam,
                       MAX(paper.display_filename) AS question_paper_name,
                       COUNT(p.id) AS page_count, s.created_at, s.status,
                       latest_mark.provider AS evaluator_provider,
                       latest_mark.model_name AS evaluator_model,
                       latest_mark.succeeded AS evaluator_succeeded,
                       CASE
                           WHEN s.student_id IS NULL THEN 'SCANNED'
                           WHEN EXISTS (SELECT 1 FROM marking_runs successful_mark
                               WHERE successful_mark.submission_id = s.id AND successful_mark.succeeded = TRUE)
                               THEN 'MARKED'
                           WHEN EXISTS (SELECT 1 FROM transcription_runs successful_read
                               WHERE successful_read.submission_id = s.id AND successful_read.succeeded = TRUE)
                               THEN 'READ'
                           ELSE 'IDENTIFIED'
                       END AS processing_stage,
                       CASE
                           WHEN s.student_id IS NOT NULL
                               AND EXISTS (SELECT 1 FROM transcription_runs successful_read
                                   WHERE successful_read.submission_id = s.id AND successful_read.succeeded = TRUE)
                               AND NOT EXISTS (SELECT 1 FROM exam_rubrics rubric
                                   WHERE rubric.exam_id = e.id AND BTRIM(rubric.rubric_text) <> '')
                               AND (latest_job.id IS NULL
                                   OR (latest_job.job_type = 'READ' AND latest_job.status = 'SUCCEEDED'))
                               THEN 'WAITING_FOR_RUBRIC'
                           ELSE latest_job.status
                       END AS processing_state,
                       latest_job.failure_reason AS processing_failure_reason,
                       latest_job.job_type AS processing_job_type
                FROM answer_submissions s
                JOIN exams e ON e.id = s.exam_id
                JOIN users scanner ON scanner.id = s.scanner_user_id
                LEFT JOIN students student ON student.id = s.student_id
                LEFT JOIN question_papers paper ON paper.id = s.question_paper_id
                LEFT JOIN answer_pages p ON p.submission_id = s.id
                LEFT JOIN LATERAL (
                    SELECT provider, model_name, succeeded
                    FROM marking_runs
                    WHERE submission_id = s.id
                    ORDER BY started_at DESC, id DESC
                    LIMIT 1
                ) latest_mark ON TRUE
                LEFT JOIN LATERAL (
                    SELECT id, job_type, status, failure_reason
                    FROM processing_jobs
                    WHERE submission_id = s.id
                    ORDER BY created_at DESC, id DESC
                    LIMIT 1
                ) latest_job ON TRUE
                WHERE 1 = 1
                """);
        List<Object> parameters = new ArrayList<>();
        addScope(sql, parameters, scannerUsername, "scanner.username");
        addFilter(sql, parameters, examId, "e.id = ?");
        addFilter(sql, parameters, subject, "e.subject_name = ?");
        addFilter(sql, parameters, branch, "e.branch = ?");
        addFilter(sql, parameters, year, "e.year = ?");
        addFilter(sql, parameters, semester, "e.semester = ?");
        addFilter(sql, parameters, section, "student.section = ?");
        if (!normalizedPrefix.isEmpty()) {
            sql.append(" AND LEFT(student.roll_number, LENGTH(?)) = ?");
            parameters.add(normalizedPrefix);
            parameters.add(normalizedPrefix);
        }
        if (identityStatus != null && !identityStatus.isBlank()) {
            switch (identityStatus) {
                case "IDENTIFIED" -> sql.append(" AND s.student_id IS NOT NULL AND NOT s.branch_year_mismatch AND NOT s.duplicate_for_exam");
                case "NEEDS_STUDENT" -> sql.append(" AND s.student_id IS NULL");
                case "FLAGGED" -> sql.append(" AND s.student_id IS NOT NULL AND (s.branch_year_mismatch OR s.duplicate_for_exam)");
                default -> throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "Choose a valid identity status.");
            }
        }
        sql.append(" GROUP BY s.id, e.id, scanner.id, student.id, latest_mark.provider, latest_mark.model_name, "
                + "latest_mark.succeeded, latest_job.id, latest_job.job_type, latest_job.status, "
                + "latest_job.failure_reason ORDER BY s.created_at DESC, s.id DESC");
        sql.append(" LIMIT ? OFFSET ?");
        parameters.add(limit);
        parameters.add(offset);

        return jdbcTemplate.query(sql.toString(), (resultSet, rowNumber) -> new SubmissionListItem(
                resultSet.getObject("submission_id", UUID.class),
                resultSet.getObject("exam_id", UUID.class),
                resultSet.getString("exam_name"),
                resultSet.getString("subject_name"),
                resultSet.getString("branch"),
                resultSet.getInt("year"),
                nullableInt(resultSet, "semester"),
                resultSet.getString("question_paper_name"),
                resultSet.getString("scanner_name"),
                resultSet.getString("scanner_username"),
                resultSet.getInt("page_count"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getString("status"),
                resultSet.getString("roll_number"),
                resultSet.getString("student_branch"),
                nullableInt(resultSet, "student_year"),
                resultSet.getString("student_section"),
                resultSet.getBoolean("branch_year_mismatch"),
                resultSet.getBoolean("duplicate_for_exam"),
                resultSet.getString("evaluator_provider"),
                resultSet.getString("evaluator_model"),
                nullableBoolean(resultSet, "evaluator_succeeded"),
                SubmissionProcessingStage.valueOf(resultSet.getString("processing_stage")),
                resultSet.getString("processing_state") == null ? null
                        : SubmissionProcessingState.valueOf(resultSet.getString("processing_state")),
                resultSet.getString("processing_failure_reason"),
                resultSet.getString("processing_job_type") == null ? null
                        : ProcessingJobType.valueOf(resultSet.getString("processing_job_type"))), parameters.toArray());
    }

    private void validatePageSize(int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw badRequest("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
    }

    private org.springframework.web.server.ResponseStatusException badRequest(String message) {
        return new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, message);
    }

    public FilterOptions filterOptions(String scannerUsername) {
        StringBuilder sql = new StringBuilder("""
                SELECT DISTINCT e.id AS exam_id, e.name AS exam_name,
                       e.subject_name, e.branch, e.year, e.semester
                FROM exams e
                LEFT JOIN answer_submissions s ON s.exam_id = e.id
                LEFT JOIN users scanner ON scanner.id = s.scanner_user_id
                WHERE 1 = 1
                """);
        List<Object> parameters = new ArrayList<>();
        if (scannerUsername != null) {
            sql.append(" AND scanner.username = ? AND s.id IS NOT NULL");
            parameters.add(scannerUsername);
        }
        sql.append(" ORDER BY e.name, e.subject_name, e.branch, e.year, e.semester, e.id");

        List<ExamOption> exams = new ArrayList<>();
        List<String> subjects = new ArrayList<>();
        List<String> branches = new ArrayList<>();
        List<Integer> years = new ArrayList<>();
        List<Integer> semesters = new ArrayList<>();
        List<String> sections = new ArrayList<>();
        jdbcTemplate.query(sql.toString(), resultSet -> {
            exams.add(new ExamOption(resultSet.getObject("exam_id", UUID.class),
                    resultSet.getString("exam_name"), resultSet.getString("subject_name"),
                    resultSet.getString("branch"), resultSet.getInt("year"), nullableInt(resultSet, "semester")));
            addDistinct(subjects, resultSet.getString("subject_name"));
            addDistinct(branches, resultSet.getString("branch"));
            addDistinct(years, resultSet.getInt("year"));
            Integer semester = nullableInt(resultSet, "semester");
            if (semester != null) addDistinct(semesters, semester);
        }, parameters.toArray());
        StringBuilder sectionSql = new StringBuilder("""
                SELECT DISTINCT student.section
                FROM answer_submissions s
                JOIN students student ON student.id = s.student_id
                JOIN users scanner ON scanner.id = s.scanner_user_id
                WHERE student.section IS NOT NULL
                """);
        List<Object> sectionParameters = new ArrayList<>();
        if (scannerUsername != null) {
            sectionSql.append(" AND scanner.username = ?");
            sectionParameters.add(scannerUsername);
        }
        sectionSql.append(" ORDER BY student.section");
        sections.addAll(jdbcTemplate.query(sectionSql.toString(), (rs, row) -> rs.getString("section"),
                sectionParameters.toArray()));
        return new FilterOptions(List.copyOf(exams), List.copyOf(subjects),
                List.copyOf(branches), List.copyOf(years), List.copyOf(semesters), List.copyOf(sections));
    }

    public List<BrowseExamGroup> browse(String scannerUsername) {
        StringBuilder sql = new StringBuilder("""
                SELECT e.branch, e.year, e.semester, e.id AS exam_id, e.name AS exam_name,
                       e.subject_name, COUNT(s.id) AS submission_count,
                       COUNT(s.id) FILTER (WHERE s.student_id IS NOT NULL) AS identified_count,
                       COUNT(s.id) FILTER (WHERE s.id IS NOT NULL AND s.student_id IS NULL) AS needs_student_count
                FROM exams e
                LEFT JOIN answer_submissions s ON s.exam_id = e.id
                """);
        List<Object> parameters = new ArrayList<>();
        if (scannerUsername != null) {
            sql.append(" AND s.scanner_user_id = (SELECT id FROM users WHERE username = ?)");
            parameters.add(scannerUsername);
        }
        sql.append(" GROUP BY e.id, e.branch, e.year, e.semester");
        if (scannerUsername != null) {
            sql.append(" HAVING COUNT(s.id) > 0");
        }
        sql.append(" ORDER BY e.branch, e.year, e.semester, e.name, e.id");

        return jdbcTemplate.query(sql.toString(), (resultSet, rowNumber) -> new BrowseExamGroup(
                resultSet.getString("branch"), resultSet.getInt("year"), nullableInt(resultSet, "semester"),
                resultSet.getObject("exam_id", UUID.class), resultSet.getString("exam_name"),
                resultSet.getString("subject_name"), resultSet.getLong("submission_count"),
                resultSet.getLong("identified_count"), resultSet.getLong("needs_student_count")),
                parameters.toArray());
    }

    public List<SubmissionPageItem> pages(UUID submissionId, String scannerUsername) {
        StringBuilder sql = new StringBuilder("""
                SELECT p.page_number, p.stored_filename, p.content_type
                FROM answer_pages p
                JOIN answer_submissions s ON s.id = p.submission_id
                WHERE s.id = ?
                """);
        List<Object> parameters = new ArrayList<>();
        parameters.add(submissionId);
        if (scannerUsername != null) {
            sql.append(" AND s.scanner_user_id = (SELECT id FROM users WHERE username = ?)");
            parameters.add(scannerUsername);
        }
        sql.append(" ORDER BY p.page_number");
        List<SubmissionPageItem> pages = jdbcTemplate.query(sql.toString(), (resultSet, rowNumber) ->
                new SubmissionPageItem(
                        resultSet.getInt("page_number"),
                        resultSet.getString("stored_filename"),
                        resultSet.getString("content_type")), parameters.toArray());
        if (pages.isEmpty()) {
            boolean exists = Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM answer_submissions WHERE id = ?)", Boolean.class, submissionId));
            if (!exists || scannerUsername != null) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Submission not found.");
            }
        }
        return pages;
    }

    private static void addScope(
            StringBuilder sql, List<Object> parameters, String scannerUsername, String column) {
        if (scannerUsername != null) {
            sql.append(" AND ").append(column).append(" = ?");
            parameters.add(scannerUsername);
        }
    }

    private static void addFilter(StringBuilder sql, List<Object> parameters, Object value, String condition) {
        if (value != null && (!(value instanceof String string) || !string.isBlank())) {
            sql.append(" AND ").append(condition);
            parameters.add(value);
        }
    }

    private static <T> void addDistinct(List<T> values, T value) {
        if (!values.contains(value)) {
            values.add(value);
        }
    }

    public record SubmissionListItem(
            UUID submissionId, UUID examId, String examName, String subjectName, String branch,
            int year, Integer semester, String questionPaperName, String scannerName, String scannerUsername,
            int pageCount, Instant submittedAt, String status, String studentRollNumber,
            String studentBranch, Integer studentYear, String studentSection,
            boolean branchYearMismatch, boolean duplicateForExam,
            String evaluatorProvider, String evaluatorModel, Boolean evaluatorSucceeded,
            SubmissionProcessingStage processingStage, SubmissionProcessingState processingState,
            String processingFailureReason, ProcessingJobType processingJobType) {
        public ScannerSubmissionListItem forScanner() {
            return new ScannerSubmissionListItem(submissionId, examId, examName, subjectName, branch,
                    year, semester, questionPaperName, scannerName, pageCount, submittedAt, status,
                    studentRollNumber, studentBranch, studentYear, studentSection,
                    branchYearMismatch, duplicateForExam);
        }
    }

    public record ScannerSubmissionListItem(
            UUID submissionId, UUID examId, String examName, String subjectName, String branch,
            int year, Integer semester, String questionPaperName, String scannerName,
            int pageCount, Instant submittedAt, String status, String studentRollNumber,
            String studentBranch, Integer studentYear, String studentSection,
            boolean branchYearMismatch, boolean duplicateForExam) {}

    public record SubmissionPage(int page, int size, boolean hasNext, List<SubmissionListItem> submissions) {}

    public record SubmissionPageItem(int pageNumber, String storedFilename, String contentType) {}

    public record ExamOption(UUID id, String name, String subjectName, String branch, int year, Integer semester) {}

    public record FilterOptions(
            List<ExamOption> exams, List<String> subjects, List<String> branches,
            List<Integer> years, List<Integer> semesters, List<String> sections) {}

    public record BrowseExamGroup(
            String branch, int year, Integer semester, UUID examId, String examName,
            String subjectName, long submissionCount, long identifiedCount, long needsStudentCount) {}

    private static Integer nullableInt(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static Boolean nullableBoolean(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        boolean value = rs.getBoolean(column);
        return rs.wasNull() ? null : value;
    }
}
