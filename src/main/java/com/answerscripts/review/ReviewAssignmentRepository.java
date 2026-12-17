package com.answerscripts.review;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ReviewAssignmentRepository {

    private final JdbcTemplate jdbc;

    ReviewAssignmentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    boolean lockExam(UUID examId) {
        return !jdbc.query("SELECT id FROM exams WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getObject("id", UUID.class), examId).isEmpty();
    }

    boolean examExists(UUID examId) {
        Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM exams WHERE id = ?)",
                Boolean.class, examId);
        return Boolean.TRUE.equals(exists);
    }

    String examName(UUID examId) {
        List<String> names = jdbc.query("SELECT name FROM exams WHERE id = ?",
                (rs, row) -> rs.getString("name"), examId);
        return names.isEmpty() ? null : names.getFirst();
    }

    UUID enabledExamControllerId(String username) {
        return enabledUserId(username, "EXAM_CONTROLLER");
    }

    UUID enabledFacultyId(String username) {
        return enabledUserId(username, "FACULTY");
    }

    UUID enabledSuperAdminId(String username) {
        return enabledUserId(username, "SUPER_ADMIN");
    }

    private UUID enabledUserId(String username, String role) {
        List<UUID> ids = jdbc.query("SELECT id FROM users WHERE username = ? AND enabled = TRUE AND role = ?",
                (rs, row) -> rs.getObject("id", UUID.class), username, role);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    List<FacultyRecord> enabledFaculty() {
        return jdbc.query("""
                SELECT id, username, display_name
                FROM users
                WHERE enabled = TRUE AND role = 'FACULTY'
                ORDER BY display_name, username, id
                """, (rs, row) -> new FacultyRecord(rs.getObject("id", UUID.class),
                rs.getString("username"), rs.getString("display_name")));
    }

    List<UUID> lockEnabledFacultyIds(List<UUID> facultyIds) {
        if (facultyIds.isEmpty()) return List.of();
        String placeholders = String.join(", ", java.util.Collections.nCopies(facultyIds.size(), "?"));
        List<Object> args = new ArrayList<>(facultyIds);
        return jdbc.query("SELECT id FROM users WHERE enabled = TRUE AND role = 'FACULTY' AND id IN ("
                        + placeholders + ") ORDER BY id FOR SHARE",
                (rs, row) -> rs.getObject("id", UUID.class), args.toArray());
    }

    List<UUID> lockAssignableSubmissions(UUID examId) {
        return jdbc.query("""
                SELECT submission.id
                FROM answer_submissions submission
                WHERE submission.exam_id = ?
                  AND EXISTS (
                      SELECT 1 FROM marking_runs run
                      WHERE run.submission_id = submission.id AND run.succeeded = TRUE
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM review_assignments assignment
                      WHERE assignment.submission_id = submission.id AND assignment.active = TRUE
                  )
                ORDER BY submission.created_at, submission.id
                FOR UPDATE OF submission
                """, (rs, row) -> rs.getObject("id", UUID.class), examId);
    }

    long countAssignableSubmissions(UUID examId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM answer_submissions submission
                WHERE submission.exam_id = ?
                  AND EXISTS (
                      SELECT 1 FROM marking_runs run
                      WHERE run.submission_id = submission.id AND run.succeeded = TRUE
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM review_assignments assignment
                      WHERE assignment.submission_id = submission.id AND assignment.active = TRUE
                  )
                """, Long.class, examId);
        return count == null ? 0 : count;
    }

    void insertAssignment(UUID submissionId, UUID facultyId, UUID assignedBy) {
        jdbc.update("""
                INSERT INTO review_assignments (submission_id, faculty_user_id, assigned_by)
                VALUES (?, ?, ?)
                """, submissionId, facultyId, assignedBy);
    }

    void insertReassignment(UUID submissionId, UUID facultyId, UUID assignedBy, UUID previousAssignmentId) {
        jdbc.update("""
                INSERT INTO review_assignments
                    (submission_id, faculty_user_id, assigned_by, initial_marking_run_id, opened_at)
                SELECT submission_id, ?, ?, initial_marking_run_id, opened_at
                FROM review_assignments WHERE id = ?
                """, facultyId, assignedBy, previousAssignmentId);
    }

    boolean lockSubmissionInExam(UUID submissionId, UUID examId) {
        return !jdbc.query("""
                SELECT id FROM answer_submissions
                WHERE id = ? AND exam_id = ? FOR UPDATE
                """, (rs, row) -> rs.getObject("id", UUID.class), submissionId, examId).isEmpty();
    }

    ActiveAssignment lockActiveAssignment(UUID submissionId) {
        List<ActiveAssignment> assignments = jdbc.query("""
                SELECT id, faculty_user_id FROM review_assignments
                WHERE submission_id = ? AND active = TRUE FOR UPDATE
                """, (rs, row) -> new ActiveAssignment(rs.getObject("id", UUID.class),
                rs.getObject("faculty_user_id", UUID.class)), submissionId);
        return assignments.isEmpty() ? null : assignments.getFirst();
    }

    boolean deactivateAssignment(UUID assignmentId) {
        return jdbc.update("UPDATE review_assignments SET active = FALSE WHERE id = ? AND active = TRUE",
                assignmentId) == 1;
    }

    long countActiveAssignments(UUID examId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM review_assignments assignment
                JOIN answer_submissions submission ON submission.id = assignment.submission_id
                WHERE submission.exam_id = ? AND assignment.active = TRUE
                """, Long.class, examId);
        return count == null ? 0 : count;
    }

    List<AssignmentRecord> activeAssignments(UUID examId, int pageSize, long offset) {
        return jdbc.query("""
                SELECT submission.id AS submission_id, faculty.id AS faculty_id,
                       faculty.username AS faculty_username, faculty.display_name AS faculty_display_name,
                       assignment.assigned_at,
                       CASE WHEN final_result.submission_id IS NOT NULL THEN 'FINALIZED'
                            WHEN assignment.opened_at IS NULL THEN 'ASSIGNED' ELSE 'IN_REVIEW' END AS review_status
                FROM review_assignments assignment
                JOIN answer_submissions submission ON submission.id = assignment.submission_id
                JOIN users faculty ON faculty.id = assignment.faculty_user_id
                LEFT JOIN final_totals final_result ON final_result.submission_id = submission.id
                WHERE submission.exam_id = ? AND assignment.active = TRUE
                ORDER BY assignment.assigned_at DESC, assignment.id DESC
                LIMIT ? OFFSET ?
                """, (rs, row) -> new AssignmentRecord(rs.getObject("submission_id", UUID.class),
                rs.getObject("faculty_id", UUID.class), rs.getString("faculty_username"),
                rs.getString("faculty_display_name"), instant(rs.getTimestamp("assigned_at")),
                ReviewStatus.valueOf(rs.getString("review_status"))),
                examId, pageSize, offset);
    }

    AssignmentRecord activeAssignment(UUID submissionId) {
        List<AssignmentRecord> rows = jdbc.query("""
                SELECT submission.id AS submission_id, faculty.id AS faculty_id,
                       faculty.username AS faculty_username, faculty.display_name AS faculty_display_name,
                       assignment.assigned_at,
                       CASE WHEN final_result.submission_id IS NOT NULL THEN 'FINALIZED'
                            WHEN assignment.opened_at IS NULL THEN 'ASSIGNED' ELSE 'IN_REVIEW' END AS review_status
                FROM review_assignments assignment
                JOIN answer_submissions submission ON submission.id = assignment.submission_id
                JOIN users faculty ON faculty.id = assignment.faculty_user_id
                LEFT JOIN final_totals final_result ON final_result.submission_id = submission.id
                WHERE submission.id = ? AND assignment.active = TRUE
                """, (rs, row) -> new AssignmentRecord(rs.getObject("submission_id", UUID.class),
                rs.getObject("faculty_id", UUID.class), rs.getString("faculty_username"),
                rs.getString("faculty_display_name"), instant(rs.getTimestamp("assigned_at")),
                ReviewStatus.valueOf(rs.getString("review_status"))), submissionId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    long countMyReviews(UUID facultyId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM review_assignments
                WHERE faculty_user_id = ? AND active = TRUE
                """, Long.class, facultyId);
        return count == null ? 0 : count;
    }

    List<MyReviewRecord> myReviews(UUID facultyId, int pageSize, long offset) {
        return jdbc.query("""
                SELECT submission.id::text AS submission_number, exam.name AS exam_name,
                       exam.subject_name,
                       CASE WHEN final_result.submission_id IS NOT NULL THEN 'FINALIZED'
                            WHEN assignment.opened_at IS NULL THEN 'ASSIGNED' ELSE 'IN_REVIEW' END AS review_status
                FROM review_assignments assignment
                JOIN answer_submissions submission ON submission.id = assignment.submission_id
                JOIN exams exam ON exam.id = submission.exam_id
                LEFT JOIN final_totals final_result ON final_result.submission_id = submission.id
                WHERE assignment.faculty_user_id = ? AND assignment.active = TRUE
                ORDER BY assignment.assigned_at DESC, assignment.id DESC
                LIMIT ? OFFSET ?
                """, (rs, row) -> new MyReviewRecord(rs.getString("submission_number"),
                rs.getString("exam_name"), rs.getString("subject_name"),
                ReviewStatus.valueOf(rs.getString("review_status"))), facultyId, pageSize, offset);
    }

    private String instant(Timestamp timestamp) {
        return timestamp.toInstant().toString();
    }

    record FacultyRecord(UUID id, String username, String displayName) {}

    record AssignmentRecord(UUID submissionId, UUID facultyId, String facultyUsername,
                            String facultyDisplayName, String assignedAt, ReviewStatus status) {}

    record ActiveAssignment(UUID id, UUID facultyId) {}

    record MyReviewRecord(String submissionNumber, String examName, String subjectName, ReviewStatus status) {}
}
