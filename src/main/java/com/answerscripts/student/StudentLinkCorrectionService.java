package com.answerscripts.student;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentLinkCorrectionService {

    private final JdbcTemplate jdbcTemplate;
    private final StudentConfirmationService confirmationService;

    public StudentLinkCorrectionService(JdbcTemplate jdbcTemplate, StudentConfirmationService confirmationService) {
        this.jdbcTemplate = jdbcTemplate;
        this.confirmationService = confirmationService;
    }

    public StudentLinkDetails details(UUID submissionId, String scannerUsername) {
        String scope = scannerUsername == null ? "" : " AND scanner.username = ?";
        String sql = """
                SELECT s.id, s.status, linked.id AS student_id, linked.roll_number, linked.name,
                       linked.branch, linked.year_of_study, linked.section
                FROM answer_submissions s
                JOIN users scanner ON scanner.id = s.scanner_user_id
                LEFT JOIN students linked ON linked.id = s.student_id
                WHERE s.id = ?
                """ + scope;
        List<StudentLinkRow> submissions = scannerUsername == null
                ? jdbcTemplate.query(sql, (rs, row) -> new StudentLinkRow(
                        rs.getObject("id", UUID.class), rs.getString("status"), studentDetails(rs, "student_id")), submissionId)
                : jdbcTemplate.query(sql, (rs, row) -> new StudentLinkRow(
                        rs.getObject("id", UUID.class), rs.getString("status"), studentDetails(rs, "student_id")),
                        submissionId, scannerUsername);
        if (submissions.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found.");
        StudentLinkRow submission = submissions.getFirst();
        return new StudentLinkDetails(submission.submissionId(), submission.status(), submission.student(), history(submissionId));
    }

    @Transactional
    public CorrectionResult correct(
            UUID submissionId,
            String controllerUsername,
            String rollNumber,
            boolean confirmBranchYearMismatch,
            boolean confirmDuplicate) {
        List<CurrentLink> links = jdbcTemplate.query("""
                SELECT s.student_id
                FROM answer_submissions s
                WHERE s.id = ? AND s.student_id IS NOT NULL
                FOR UPDATE
                """, (rs, row) -> new CurrentLink(rs.getObject("student_id", UUID.class)), submissionId);
        if (links.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Identified submission not found.");
        CurrentLink oldLink = links.getFirst();

        StudentConfirmationService.StudentCheckView check =
                confirmationService.checkForCorrection(submissionId, rollNumber);
        if (!check.found()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found. Check the roll number first.");
        if (check.branchYearMismatch() && !confirmBranchYearMismatch) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Confirm anyway is required because the student's branch or year differs from the exam.");
        }
        if (check.duplicateSubmissionId() != null && !confirmDuplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Confirm anyway is required because this student already has a submission for this exam.");
        }
        UUID newStudentId = check.student().id();
        if (oldLink.studentId().equals(newStudentId)) {
            return new CorrectionResult(submissionId, false, check.student());
        }

        UUID controllerId = enabledUserId(controllerUsername);
        int changed = jdbcTemplate.update("""
                UPDATE answer_submissions
                SET student_id = ?, identity_confirmed_by = ?, identity_confirmed_at = CURRENT_TIMESTAMP,
                    branch_year_mismatch = ?, duplicate_for_exam = ?
                WHERE id = ? AND student_id = ?
                """, newStudentId, controllerId, check.branchYearMismatch(),
                check.duplicateSubmissionId() != null, submissionId, oldLink.studentId());
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT, "The student link changed while you were editing it.");

        jdbcTemplate.update("""
                INSERT INTO student_link_changes (id, submission_id, old_student_id, new_student_id, changed_by)
                VALUES (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), submissionId, oldLink.studentId(), newStudentId, controllerId);
        return new CorrectionResult(submissionId, true, check.student());
    }

    private List<StudentLinkHistoryItem> history(UUID submissionId) {
        return jdbcTemplate.query("""
                SELECT old_student.roll_number AS old_roll, old_student.name AS old_name,
                       old_student.branch AS old_branch, old_student.year_of_study AS old_year,
                       old_student.section AS old_section,
                       new_student.roll_number AS new_roll, new_student.name AS new_name,
                       new_student.branch AS new_branch, new_student.year_of_study AS new_year,
                       new_student.section AS new_section,
                       editor.username AS changed_by, change.changed_at
                FROM student_link_changes link_change
                JOIN students old_student ON old_student.id = link_change.old_student_id
                JOIN students new_student ON new_student.id = link_change.new_student_id
                JOIN users editor ON editor.id = link_change.changed_by
                WHERE link_change.submission_id = ?
                ORDER BY link_change.changed_at DESC, link_change.id DESC
                """, (rs, row) -> new StudentLinkHistoryItem(
                new StudentSummary(rs.getString("old_roll"), rs.getString("old_name"), rs.getString("old_branch"),
                        rs.getObject("old_year", Integer.class), rs.getString("old_section")),
                new StudentSummary(rs.getString("new_roll"), rs.getString("new_name"), rs.getString("new_branch"),
                        rs.getObject("new_year", Integer.class), rs.getString("new_section")),
                rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant().toString()), submissionId);
    }

    private UUID enabledUserId(String username) {
        List<UUID> ids = jdbcTemplate.query("SELECT id FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), username);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The signed-in account is not enabled.");
        return ids.getFirst();
    }

    private static StudentConfirmationService.StudentDetails studentDetails(java.sql.ResultSet rs, String idColumn)
            throws java.sql.SQLException {
        UUID id = rs.getObject(idColumn, UUID.class);
        return id == null ? null : new StudentConfirmationService.StudentDetails(id,
                rs.getString("roll_number"), rs.getString("name"), rs.getString("branch"),
                rs.getObject("year_of_study", Integer.class), rs.getString("section"));
    }

    private record CurrentLink(UUID studentId) {}
    private record StudentLinkRow(UUID submissionId, String status,
                                  StudentConfirmationService.StudentDetails student) {}

    public record StudentSummary(String rollNumber, String name, String branch, Integer yearOfStudy, String section) {}
    public record StudentLinkHistoryItem(StudentSummary oldStudent, StudentSummary newStudent,
                                         String changedBy, String changedAt) {}
    public record StudentLinkDetails(UUID submissionId, String status,
                                     StudentConfirmationService.StudentDetails student,
                                     List<StudentLinkHistoryItem> history) {}
    public record CorrectionResult(UUID submissionId, boolean changed,
                                   StudentConfirmationService.StudentDetails student) {}
}
