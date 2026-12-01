package com.answerscripts.student;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.answerscripts.processing.ProcessingAutomationService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentConfirmationService {

    private final JdbcTemplate jdbcTemplate;
    private final ProcessingAutomationService processingAutomationService;

    public StudentConfirmationService(
            JdbcTemplate jdbcTemplate, ProcessingAutomationService processingAutomationService) {
        this.jdbcTemplate = jdbcTemplate;
        this.processingAutomationService = processingAutomationService;
    }

    public ConfirmationPageView page(UUID submissionId, String scannerUsername) {
        return ownedSubmission(submissionId, scannerUsername, false, true).page();
    }

    public StudentCheckView check(UUID submissionId, String scannerUsername, String rollNumber) {
        SubmissionContext context = ownedSubmission(submissionId, scannerUsername, false, false).context();
        requireNotIdentified(context.status());
        return checkRollNumber(context, rollNumber);
    }

    public StudentCheckView checkForCorrection(UUID submissionId, String rollNumber) {
        List<SubmissionContext> rows = jdbcTemplate.query("""
                SELECT s.id, s.status, e.id AS exam_id, e.name AS exam_name, e.branch AS exam_branch, e.year AS exam_year
                FROM answer_submissions s JOIN exams e ON e.id = s.exam_id
                WHERE s.id = ? AND s.student_id IS NOT NULL
                """, (rs, row) -> new SubmissionContext(rs.getObject("id", UUID.class),
                rs.getString("status"), rs.getObject("exam_id", UUID.class), rs.getString("exam_name"),
                rs.getString("exam_branch"), rs.getInt("exam_year")), submissionId);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Identified submission not found.");
        return checkRollNumber(rows.getFirst(), rollNumber);
    }

    private StudentCheckView checkRollNumber(SubmissionContext context, String rollNumber) {
        String normalizedRoll = normalizeRollNumber(rollNumber);
        if (normalizedRoll.isEmpty()) throw badRequest("Enter a roll number.");
        if (normalizedRoll.length() > 120) throw badRequest("Roll number is longer than 120 characters.");

        StudentDetails student = findStudent(normalizedRoll);
        if (student == null) {
            return new StudentCheckView(false, null,
                    suggestedRollNumbers(context.examBranch(), normalizedRoll), false, null);
        }
        boolean branchYearMismatch = !student.branch().equalsIgnoreCase(context.examBranch())
                || (student.yearOfStudy() != null && student.yearOfStudy() != context.examYear());
        UUID duplicate = duplicateSubmission(context, student.id());
        return new StudentCheckView(true, student, List.of(), branchYearMismatch, duplicate);
    }

    @Transactional
    public ConfirmationResult confirm(
            UUID submissionId,
            String scannerUsername,
            String rollNumber,
            boolean confirmBranchYearMismatch,
            boolean confirmDuplicate) {
        SubmissionContext context = ownedSubmission(submissionId, scannerUsername, true, false).context();
        requireNotIdentified(context.status());
        String normalizedRoll = normalizeRollNumber(rollNumber);
        if (normalizedRoll.isEmpty()) throw badRequest("Enter a roll number.");
        if (normalizedRoll.length() > 120) throw badRequest("Roll number is longer than 120 characters.");
        StudentDetails student = findStudent(normalizedRoll);
        if (student == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found. Check the roll number first.");

        boolean branchYearMismatch = !student.branch().equalsIgnoreCase(context.examBranch())
                || (student.yearOfStudy() != null && student.yearOfStudy() != context.examYear());
        UUID duplicate = duplicateSubmission(context, student.id());
        if (branchYearMismatch && !confirmBranchYearMismatch) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Confirm anyway is required because the student's branch or year differs from the exam.");
        }
        if (duplicate != null && !confirmDuplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Confirm anyway is required because this student already has a submission for this exam.");
        }

        UUID confirmerId = enabledUserId(scannerUsername);
        int changed = jdbcTemplate.update("""
                UPDATE answer_submissions
                SET student_id = ?, status = 'IDENTIFIED', identity_confirmed_by = ?,
                    identity_confirmed_at = CURRENT_TIMESTAMP, branch_year_mismatch = ?, duplicate_for_exam = ?
                WHERE id = ? AND scanner_user_id = ? AND status = 'SCANNED'
                """, student.id(), confirmerId, branchYearMismatch, duplicate != null,
                submissionId, confirmerId);
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "This submission has already been identified.");
        processingAutomationService.queueReadAfterIdentification(submissionId);
        return new ConfirmationResult(submissionId, "IDENTIFIED", student, branchYearMismatch, duplicate != null, duplicate);
    }

    private OwnedSubmission ownedSubmission(UUID submissionId, String username, boolean lock, boolean withStudent) {
        String lockClause = lock ? " FOR UPDATE OF s" : "";
        String sql = """
                SELECT s.id, s.status, e.id AS exam_id, e.name AS exam_name, e.branch AS exam_branch,
                       e.year AS exam_year, first_page.page_number,
                       linked.id AS linked_student_id, linked.roll_number, linked.name,
                       linked.branch AS student_branch, linked.year_of_study, linked.section,
                       s.branch_year_mismatch, s.duplicate_for_exam
                FROM answer_submissions s
                JOIN users scanner ON scanner.id = s.scanner_user_id
                JOIN exams e ON e.id = s.exam_id
                LEFT JOIN answer_pages first_page ON first_page.submission_id = s.id AND first_page.page_number = 1
                LEFT JOIN students linked ON linked.id = s.student_id
                WHERE s.id = ? AND scanner.username = ?
                """ + lockClause;
        List<OwnedSubmission> rows = jdbcTemplate.query(sql, (rs, row) -> {
            SubmissionContext context = new SubmissionContext(rs.getObject("id", UUID.class),
                    rs.getString("status"), rs.getObject("exam_id", UUID.class),
                    rs.getString("exam_name"), rs.getString("exam_branch"), rs.getInt("exam_year"));
            StudentDetails linkedStudent = rs.getObject("linked_student_id", UUID.class) == null ? null
                    : new StudentDetails(rs.getObject("linked_student_id", UUID.class), rs.getString("roll_number"),
                    rs.getString("name"), rs.getString("student_branch"),
                    rs.getObject("year_of_study", Integer.class), rs.getString("section"));
            ConfirmationPageView page = new ConfirmationPageView(context.submissionId(), context.examName(),
                    context.examBranch(), context.examYear(), "/api/submissions/" + context.submissionId()
                    + "/pages/1/image", context.status(), withStudent ? linkedStudent : null,
                    rs.getBoolean("branch_year_mismatch"), rs.getBoolean("duplicate_for_exam"));
            if (rs.getObject("page_number") == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission's first page was not found.");
            }
            return new OwnedSubmission(context, page);
        }, submissionId, username);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found.");
        return rows.getFirst();
    }

    private StudentDetails findStudent(String rollNumber) {
        List<StudentDetails> students = jdbcTemplate.query("""
                SELECT id, roll_number, name, branch, year_of_study, section
                FROM students WHERE roll_number = ?
                """, (rs, row) -> new StudentDetails(rs.getObject("id", UUID.class),
                rs.getString("roll_number"), rs.getString("name"), rs.getString("branch"),
                rs.getObject("year_of_study", Integer.class), rs.getString("section")), rollNumber);
        return students.isEmpty() ? null : students.getFirst();
    }

    private List<String> suggestedRollNumbers(String branch, String target) {
        if (target.isEmpty()) return List.of();
        List<String> candidates = jdbcTemplate.query("""
                SELECT roll_number FROM students
                WHERE branch = ? AND ABS(LENGTH(roll_number) - ?) <= 2
                """, (rs, row) -> rs.getString("roll_number"), branch, target.length());
        List<RankedSuggestion> ranked = new ArrayList<>();
        for (String candidate : candidates) {
            int distance = editDistanceAtMostTwo(target, candidate);
            if (distance <= 2) ranked.add(new RankedSuggestion(candidate, distance));
        }
        return ranked.stream().sorted(Comparator.comparingInt(RankedSuggestion::distance)
                        .thenComparing(RankedSuggestion::rollNumber))
                .limit(3).map(RankedSuggestion::rollNumber).toList();
    }

    private UUID duplicateSubmission(SubmissionContext context, UUID studentId) {
        List<UUID> duplicates = jdbcTemplate.query("""
                SELECT id FROM answer_submissions
                WHERE exam_id = ? AND student_id = ? AND id <> ?
                ORDER BY created_at, id LIMIT 1
                """, (rs, row) -> rs.getObject("id", UUID.class),
                context.examId(), studentId, context.submissionId());
        return duplicates.isEmpty() ? null : duplicates.getFirst();
    }

    private UUID enabledUserId(String username) {
        List<UUID> ids = jdbcTemplate.query("SELECT id FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), username);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The signed-in account is not enabled.");
        return ids.getFirst();
    }

    private static int editDistanceAtMostTwo(String first, String second) {
        if (Math.abs(first.length() - second.length()) > 2) return 3;
        int[] previous = new int[second.length() + 1];
        int[] current = new int[second.length() + 1];
        for (int j = 0; j <= second.length(); j++) previous[j] = j;
        for (int i = 1; i <= first.length(); i++) {
            current[0] = i;
            int rowMinimum = current[0];
            for (int j = 1; j <= second.length(); j++) {
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + (first.charAt(i - 1) == second.charAt(j - 1) ? 0 : 1));
                rowMinimum = Math.min(rowMinimum, current[j]);
            }
            if (rowMinimum > 2) return 3;
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[second.length()];
    }

    private static void requireNotIdentified(String status) {
        if (!"SCANNED".equals(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This submission has already been identified.");
        }
    }

    private static String normalizeRollNumber(String rollNumber) {
        return rollNumber == null ? "" : rollNumber.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record SubmissionContext(UUID submissionId, String status, UUID examId,
                                     String examName, String examBranch, int examYear) {}
    private record OwnedSubmission(SubmissionContext context, ConfirmationPageView page) {}
    private record RankedSuggestion(String rollNumber, int distance) {}

    public record StudentDetails(UUID id, String rollNumber, String name, String branch, Integer yearOfStudy,
                                 String section) {}
    public record StudentCheckView(boolean found, StudentDetails student, List<String> suggestions,
                                   boolean branchYearMismatch, UUID duplicateSubmissionId) {}
    public record ConfirmationPageView(UUID submissionId, String examName, String examBranch, int examYear,
                                       String firstPageImageUrl, String status, StudentDetails student,
                                       boolean branchYearMismatch, boolean duplicateForExam) {}
    public record ConfirmationResult(UUID submissionId, String status, StudentDetails student,
                                     boolean branchYearMismatch, boolean duplicateForExam,
                                     UUID duplicateSubmissionId) {}
}
