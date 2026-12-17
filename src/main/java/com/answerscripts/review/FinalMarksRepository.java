package com.answerscripts.review;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class FinalMarksRepository {

    private final JdbcTemplate jdbc;

    FinalMarksRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    boolean isFinalized(UUID submissionId) {
        Boolean result = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM final_totals WHERE submission_id = ?)",
                Boolean.class, submissionId);
        return Boolean.TRUE.equals(result);
    }

    void insertFinalMarks(UUID submissionId, UUID actorId, List<FinalMark> marks) {
        for (FinalMark mark : marks) {
            jdbc.update("""
                    INSERT INTO final_marks
                        (submission_id, question_label, marks, maximum_marks, counted, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, submissionId, mark.question(), mark.marks(), mark.maximumMarks(), mark.counted(),
                    actorId, actorId);
        }
    }

    void insertFinalTotal(UUID submissionId, BigDecimal total, BigDecimal maximum, String rubricText, UUID actorId) {
        jdbc.update("""
                INSERT INTO final_totals
                    (submission_id, total_marks, maximum_total, rubric_text, approved_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?)
                """, submissionId, total, maximum, rubricText, actorId, actorId);
    }

    FinalTotal lockFinalTotal(UUID submissionId) {
        List<FinalTotal> rows = jdbc.query("""
                SELECT total.total_marks, total.maximum_total, total.approved_by,
                       total.approved_at, total.rubric_text, submission.exam_id
                FROM final_totals total
                JOIN answer_submissions submission ON submission.id = total.submission_id
                WHERE total.submission_id = ? FOR UPDATE OF total
                """, (rs, row) -> new FinalTotal(rs.getBigDecimal("total_marks"),
                rs.getBigDecimal("maximum_total"), rs.getObject("approved_by", UUID.class),
                rs.getTimestamp("approved_at").toInstant().toString(),
                rs.getString("rubric_text"), rs.getObject("exam_id", UUID.class)), submissionId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    ReviewSnapshot activeReviewSnapshot(UUID submissionId) {
        List<ReviewSnapshot> rows = jdbc.query("""
                SELECT assignment.initial_marking_run_id, submission.exam_id
                FROM review_assignments assignment
                JOIN answer_submissions submission ON submission.id = assignment.submission_id
                WHERE assignment.submission_id = ? AND assignment.active = TRUE
                """, (rs, row) -> new ReviewSnapshot(rs.getObject("initial_marking_run_id", UUID.class),
                rs.getObject("exam_id", UUID.class)), submissionId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    FinalMark lockFinalMark(UUID submissionId, String questionLabel) {
        List<FinalMark> rows = jdbc.query("""
                SELECT question_label, marks, maximum_marks, counted
                FROM final_marks WHERE submission_id = ? AND question_label = ? FOR UPDATE
                """, (rs, row) -> new FinalMark(rs.getString("question_label"), rs.getBigDecimal("marks"),
                rs.getBigDecimal("maximum_marks"), rs.getBoolean("counted")), submissionId, questionLabel);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    List<FinalMark> finalMarks(UUID submissionId) {
        return jdbc.query("""
                SELECT question_label, marks, maximum_marks, counted
                FROM final_marks WHERE submission_id = ?
                """, (rs, row) -> new FinalMark(rs.getString("question_label"), rs.getBigDecimal("marks"),
                rs.getBigDecimal("maximum_marks"), rs.getBoolean("counted")), submissionId);
    }

    void updateFinalMark(UUID submissionId, String questionLabel, BigDecimal marks, UUID actorId) {
        jdbc.update("""
                UPDATE final_marks
                SET marks = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP
                WHERE submission_id = ? AND question_label = ?
                """, marks, actorId, submissionId, questionLabel);
    }

    void updateCounted(UUID submissionId, String questionLabel, boolean counted) {
        jdbc.update("UPDATE final_marks SET counted = ? WHERE submission_id = ? AND question_label = ?",
                counted, submissionId, questionLabel);
    }

    void updateFinalTotal(UUID submissionId, BigDecimal total, BigDecimal maximum, UUID actorId) {
        jdbc.update("""
                UPDATE final_totals SET total_marks = ?, maximum_total = ?,
                    updated_by = ?, updated_at = CURRENT_TIMESTAMP
                WHERE submission_id = ?
                """, total, maximum, actorId, submissionId);
    }

    FinalResultRecord result(UUID submissionId) {
        List<FinalResultRecord> rows = jdbc.query("""
                SELECT submission.id::text AS submission_number, total.total_marks, total.maximum_total,
                       approver.username AS approved_by, total.approved_at, total.rubric_text
                FROM final_totals total
                JOIN answer_submissions submission ON submission.id = total.submission_id
                JOIN users approver ON approver.id = total.approved_by
                WHERE total.submission_id = ?
                """, (rs, row) -> new FinalResultRecord(rs.getString("submission_number"),
                rs.getBigDecimal("total_marks"), rs.getBigDecimal("maximum_total"),
                rs.getString("approved_by"), rs.getTimestamp("approved_at").toInstant().toString(),
                rs.getString("rubric_text")), submissionId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    List<MarkChange> changes(UUID submissionId) {
        return jdbc.query("""
                SELECT change.question_label, change.old_marks, change.new_marks, change.reason,
                       actor.username AS changed_by, change.changed_at
                FROM mark_changes change
                JOIN users actor ON actor.id = change.changed_by
                WHERE change.submission_id = ?
                ORDER BY change.changed_at, change.id
                """, (rs, row) -> new MarkChange(rs.getString("question_label"),
                rs.getBigDecimal("old_marks"), rs.getBigDecimal("new_marks"), rs.getString("reason"),
                rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant().toString()), submissionId);
    }

    record FinalMark(String question, BigDecimal marks, BigDecimal maximumMarks, boolean counted) {}

    record FinalTotal(BigDecimal total, BigDecimal maximum, UUID approvedBy, String approvedAt,
                      String rubricText, UUID examId) {}

    record ReviewSnapshot(UUID markingRunId, UUID examId) {}

    record FinalResultRecord(String submissionNumber, BigDecimal total, BigDecimal maximum,
                             String approvedBy, String approvedAt, String rubricText) {}

    record MarkChange(String question, BigDecimal oldMarks, BigDecimal newMarks, String reason,
                      String changedBy, String changedAt) {}
}
