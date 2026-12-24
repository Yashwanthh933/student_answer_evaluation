package com.answerscripts.review;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class FacultyReviewRepository {

    private final JdbcTemplate jdbc;

    FacultyReviewRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    ReviewAssignment lockActiveAssignment(UUID submissionId, UUID facultyId) {
        List<ReviewAssignment> rows = jdbc.query("""
                SELECT assignment.id AS assignment_id, assignment.initial_marking_run_id,
                       assignment.opened_at, submission.id AS submission_id, submission.exam_id
                FROM review_assignments assignment
                JOIN answer_submissions submission ON submission.id = assignment.submission_id
                WHERE submission.id = ? AND assignment.faculty_user_id = ? AND assignment.active = TRUE
                FOR UPDATE OF assignment
                """, (rs, row) -> new ReviewAssignment(
                rs.getObject("assignment_id", UUID.class),
                rs.getObject("initial_marking_run_id", UUID.class),
                timestamp(rs.getTimestamp("opened_at")),
                rs.getObject("submission_id", UUID.class),
                rs.getObject("exam_id", UUID.class)), submissionId, facultyId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    UUID latestSuccessfulMarkingRun(UUID submissionId) {
        List<UUID> ids = jdbc.query("""
                SELECT id FROM marking_runs
                WHERE submission_id = ? AND succeeded = TRUE
                ORDER BY started_at DESC, id DESC LIMIT 1
                """, (rs, row) -> rs.getObject("id", UUID.class), submissionId);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    boolean setInitialMarkingRun(UUID assignmentId, UUID markingRunId) {
        return jdbc.update("""
                UPDATE review_assignments
                SET initial_marking_run_id = ?, opened_at = CURRENT_TIMESTAMP
                WHERE id = ? AND active = TRUE AND initial_marking_run_id IS NULL
                """, markingRunId, assignmentId) == 1;
    }

    void insertInitialMarks(UUID submissionId, UUID facultyId, List<InitialReviewMark> marks) {
        for (InitialReviewMark mark : marks) {
            jdbc.update("""
                    INSERT INTO review_marks
                        (submission_id, question_label, current_marks, maximum_marks, source, created_by, updated_by)
                    VALUES (?, ?, ?, ?, 'AI', ?, ?)
                    ON CONFLICT (submission_id, question_label) DO NOTHING
                    """, submissionId, mark.questionLabel(), mark.currentMarks(), mark.maximumMarks(), facultyId, facultyId);
        }
    }

    List<ReviewMark> reviewMarks(UUID submissionId) {
        return jdbc.query("""
                SELECT question_label, current_marks, maximum_marks, source
                FROM review_marks WHERE submission_id = ?
                """, (rs, row) -> new ReviewMark(rs.getString("question_label"), rs.getBigDecimal("current_marks"),
                rs.getBigDecimal("maximum_marks"), MarkSource.valueOf(rs.getString("source"))), submissionId);
    }

    ReviewMark lockReviewMark(UUID submissionId, String questionLabel) {
        List<ReviewMark> rows = jdbc.query("""
                SELECT question_label, current_marks, maximum_marks, source
                FROM review_marks WHERE submission_id = ? AND question_label = ? FOR UPDATE
                """, (rs, row) -> new ReviewMark(rs.getString("question_label"), rs.getBigDecimal("current_marks"),
                rs.getBigDecimal("maximum_marks"), MarkSource.valueOf(rs.getString("source"))),
                submissionId, questionLabel);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    List<ReviewMark> lockReviewMarks(UUID submissionId) {
        return jdbc.query("""
                SELECT question_label, current_marks, maximum_marks, source
                FROM review_marks WHERE submission_id = ? ORDER BY question_label FOR UPDATE
                """, (rs, row) -> new ReviewMark(rs.getString("question_label"), rs.getBigDecimal("current_marks"),
                rs.getBigDecimal("maximum_marks"), MarkSource.valueOf(rs.getString("source"))), submissionId);
    }

    void updateReviewMark(UUID submissionId, String questionLabel, java.math.BigDecimal marks,
                          java.math.BigDecimal maximumMarks, UUID facultyId) {
        jdbc.update("""
                UPDATE review_marks SET current_marks = ?, maximum_marks = ?, source = 'FACULTY',
                    updated_by = ?, updated_at = CURRENT_TIMESTAMP
                WHERE submission_id = ? AND question_label = ?
                """, marks, maximumMarks, facultyId, submissionId, questionLabel);
    }

    void insertMarkChange(UUID submissionId, String questionLabel, java.math.BigDecimal oldMarks,
                          java.math.BigDecimal newMarks, java.math.BigDecimal maximumMarks,
                          String reason, UUID facultyId) {
        jdbc.update("""
                INSERT INTO mark_changes
                    (submission_id, question_label, old_marks, new_marks, maximum_marks, reason, changed_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, submissionId, questionLabel, oldMarks, newMarks, maximumMarks, reason, facultyId);
    }

    List<StoredPage> pages(UUID submissionId) {
        return jdbc.query("""
                SELECT page_number, stored_filename, content_type
                FROM answer_pages WHERE submission_id = ? ORDER BY page_number ASC
                """, (rs, row) -> new StoredPage(rs.getInt("page_number"), rs.getString("stored_filename"),
                rs.getString("content_type")), submissionId);
    }

    StoredPage page(UUID submissionId, int pageNumber) {
        List<StoredPage> pages = jdbc.query("""
                SELECT page_number, stored_filename, content_type
                FROM answer_pages WHERE submission_id = ? AND page_number = ?
                """, (rs, row) -> new StoredPage(rs.getInt("page_number"), rs.getString("stored_filename"),
                rs.getString("content_type")), submissionId, pageNumber);
        return pages.isEmpty() ? null : pages.getFirst();
    }

    boolean hasNewerSuccessfulRun(UUID submissionId, UUID selectedRunId) {
        Boolean newer = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM marking_runs selected
                    JOIN marking_runs newer ON newer.submission_id = selected.submission_id
                    WHERE selected.id = ? AND selected.submission_id = ?
                      AND newer.succeeded = TRUE AND (newer.started_at, newer.id) > (selected.started_at, selected.id)
                )
                """, Boolean.class, selectedRunId, submissionId);
        return Boolean.TRUE.equals(newer);
    }

    private static String timestamp(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    record ReviewAssignment(UUID id, UUID initialMarkingRunId, String openedAt, UUID submissionId, UUID examId) {
        ReviewAssignment withInitialMarkingRunId(UUID markingRunId) {
            return new ReviewAssignment(id, markingRunId, openedAt, submissionId, examId);
        }
    }

    record ReviewMark(String questionLabel, java.math.BigDecimal currentMarks,
                      java.math.BigDecimal maximumMarks, MarkSource source) {}

    record InitialReviewMark(String questionLabel, java.math.BigDecimal currentMarks,
                             java.math.BigDecimal maximumMarks) {}

    record StoredPage(int pageNumber, String storedFilename, String contentType) {}
}
