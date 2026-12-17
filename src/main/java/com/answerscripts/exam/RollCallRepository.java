package com.answerscripts.exam;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class RollCallRepository {

    private final JdbcTemplate jdbc;

    RollCallRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    ExamRecord exam(UUID examId) {
        List<ExamRecord> rows = jdbc.query("""
                SELECT id, name, branch, year FROM exams WHERE id = ?
                """, (rs, row) -> new ExamRecord(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("branch"), rs.getInt("year")), examId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    StudentRecord studentForExam(UUID examId, UUID studentId) {
        List<StudentRecord> rows = jdbc.query("""
                SELECT student.id, student.roll_number, student.name, student.branch,
                       student.year_of_study, student.section
                FROM students student
                JOIN exams exam ON exam.id = ?
                WHERE student.id = ?
                  AND ((LOWER(student.branch) = LOWER(exam.branch) AND student.year_of_study = exam.year)
                       OR EXISTS (
                           SELECT 1 FROM answer_submissions submission
                           WHERE submission.exam_id = exam.id AND submission.student_id = student.id
                       ))
                """, (rs, row) -> student(rs), examId, studentId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    long expectedCount(String branch, int year) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM students
                WHERE LOWER(branch) = LOWER(?) AND year_of_study = ?
                """, Long.class, branch, year);
    }

    long receivedCount(UUID examId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM answer_submissions
                WHERE exam_id = ? AND student_id IS NOT NULL
                """, Long.class, examId);
    }

    long missingCount(String branch, int year, UUID examId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM students student
                WHERE LOWER(student.branch) = LOWER(?) AND student.year_of_study = ?
                  AND NOT EXISTS (
                      SELECT 1 FROM answer_submissions submission
                      WHERE submission.exam_id = ? AND submission.student_id = student.id
                  )
                """, Long.class, branch, year, examId);
    }

    long duplicateCount(UUID examId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM (
                    SELECT student_id FROM answer_submissions
                    WHERE exam_id = ? AND student_id IS NOT NULL
                    GROUP BY student_id HAVING COUNT(*) > 1
                ) duplicates
                """, Long.class, examId);
    }

    long unlinkedCount(UUID examId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM answer_submissions
                WHERE exam_id = ? AND student_id IS NULL
                """, Long.class, examId);
    }

    long outsideCount(UUID examId, String branch, int year) {
        return jdbc.queryForObject("""
                SELECT COUNT(DISTINCT student.id)
                FROM answer_submissions submission
                JOIN students student ON student.id = submission.student_id
                WHERE submission.exam_id = ?
                  AND (LOWER(student.branch) <> LOWER(?) OR student.year_of_study IS DISTINCT FROM ?)
                """, Long.class, examId, branch, year);
    }

    List<StudentRecord> missingStudents(String branch, int year, UUID examId, int limit, long offset) {
        return jdbc.query("""
                SELECT student.id, student.roll_number, student.name, student.branch,
                       student.year_of_study, student.section
                FROM students student
                WHERE LOWER(student.branch) = LOWER(?) AND student.year_of_study = ?
                  AND NOT EXISTS (
                      SELECT 1 FROM answer_submissions submission
                      WHERE submission.exam_id = ? AND submission.student_id = student.id
                  )
                ORDER BY student.roll_number, student.id
                LIMIT ? OFFSET ?
                """, (rs, row) -> student(rs), branch, year, examId, limit, offset);
    }

    List<DuplicateStudent> duplicates(UUID examId, int limit, long offset) {
        return jdbc.query("""
                SELECT student.id, student.roll_number, student.name, student.branch,
                       student.year_of_study, student.section, COUNT(*) AS submission_count,
                       (array_agg(submission.id ORDER BY submission.created_at, submission.id))[1]
                           AS first_submission_id,
                       (array_agg(submission.id ORDER BY submission.created_at, submission.id))[2]
                           AS second_submission_id
                FROM answer_submissions submission
                JOIN students student ON student.id = submission.student_id
                WHERE submission.exam_id = ?
                GROUP BY student.id
                HAVING COUNT(*) > 1
                ORDER BY student.roll_number, student.id
                LIMIT ? OFFSET ?
                """, (rs, row) -> new DuplicateStudent(student(rs), rs.getLong("submission_count"),
                rs.getObject("first_submission_id", UUID.class),
                rs.getObject("second_submission_id", UUID.class)), examId, limit, offset);
    }

    List<UnlinkedSubmission> unlinkedSubmissions(UUID examId, int limit, long offset) {
        return jdbc.query("""
                SELECT id, created_at FROM answer_submissions
                WHERE exam_id = ? AND student_id IS NULL
                ORDER BY created_at, id
                LIMIT ? OFFSET ?
                """, (rs, row) -> new UnlinkedSubmission(rs.getObject("id", UUID.class),
                rs.getTimestamp("created_at").toInstant().toString()), examId, limit, offset);
    }

    List<OutsideStudent> outsideStudents(UUID examId, String branch, int year, int limit, long offset) {
        return jdbc.query("""
                SELECT student.id, student.roll_number, student.name, student.branch,
                       student.year_of_study, student.section, COUNT(*) AS submission_count,
                       (array_agg(submission.id ORDER BY submission.created_at, submission.id))[1]
                           AS first_submission_id
                FROM answer_submissions submission
                JOIN students student ON student.id = submission.student_id
                WHERE submission.exam_id = ?
                  AND (LOWER(student.branch) <> LOWER(?) OR student.year_of_study IS DISTINCT FROM ?)
                GROUP BY student.id
                ORDER BY student.roll_number, student.id
                LIMIT ? OFFSET ?
                """, (rs, row) -> new OutsideStudent(student(rs), rs.getLong("submission_count"),
                rs.getObject("first_submission_id", UUID.class)), examId, branch, year, limit, offset);
    }

    private static StudentRecord student(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new StudentRecord(rs.getObject("id", UUID.class), rs.getString("roll_number"),
                rs.getString("name"), rs.getString("branch"), rs.getObject("year_of_study", Integer.class),
                rs.getString("section"));
    }

    record ExamRecord(UUID id, String name, String branch, int year) {}

    record StudentRecord(UUID id, String rollNumber, String name, String branch, Integer yearOfStudy,
                         String section) {}

    record DuplicateStudent(StudentRecord student, long submissionCount,
                            UUID firstSubmissionId, UUID secondSubmissionId) {}

    record UnlinkedSubmission(UUID submissionId, String submittedAt) {}

    record OutsideStudent(StudentRecord student, long submissionCount, UUID firstSubmissionId) {}
}
