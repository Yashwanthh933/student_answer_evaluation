package com.answerscripts.exam;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ExamFinalMarksExportRepository {

    private final JdbcTemplate jdbc;

    ExamFinalMarksExportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    boolean examExists(UUID examId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM exams WHERE id = ?)", Boolean.class, examId);
        return Boolean.TRUE.equals(exists);
    }

    List<ExportSummary> summaries() {
        return jdbc.query("""
                SELECT exam.id AS exam_id,
                       COUNT(submission.id) FILTER (WHERE total.submission_id IS NOT NULL) AS finalized_count,
                       COUNT(submission.id) FILTER (
                           WHERE total.submission_id IS NOT NULL AND submission.student_id IS NULL
                       ) AS finalized_without_student_count,
                       COUNT(submission.id) FILTER (WHERE total.submission_id IS NULL) AS not_finalized_count
                FROM exams exam
                LEFT JOIN answer_submissions submission ON submission.exam_id = exam.id
                LEFT JOIN final_totals total ON total.submission_id = submission.id
                GROUP BY exam.id
                ORDER BY exam.exam_date DESC, exam.name, exam.id
                """, (rs, row) -> new ExportSummary(rs.getObject("exam_id", UUID.class),
                rs.getLong("finalized_count"), rs.getLong("finalized_without_student_count"),
                rs.getLong("not_finalized_count")));
    }

    List<String> finalizedRubricSnapshots(UUID examId) {
        return jdbc.query("""
                SELECT total.rubric_text
                FROM final_totals total
                JOIN answer_submissions submission ON submission.id = total.submission_id
                WHERE submission.exam_id = ?
                GROUP BY total.rubric_text
                ORDER BY MIN(total.approved_at), total.rubric_text
                """, (rs, row) -> rs.getString("rubric_text"), examId);
    }

    List<ExportMarkRow> finalizedRows(UUID examId) {
        return jdbc.query("""
                SELECT submission.id AS submission_id, student.roll_number, student.name,
                       student.branch, student.year_of_study, student.section,
                       total.total_marks, total.maximum_total,
                       mark.question_label, mark.marks, mark.counted
                FROM answer_submissions submission
                JOIN students student ON student.id = submission.student_id
                JOIN final_totals total ON total.submission_id = submission.id
                LEFT JOIN final_marks mark ON mark.submission_id = submission.id
                WHERE submission.exam_id = ?
                ORDER BY student.roll_number, submission.id, mark.question_label
                """, (rs, row) -> new ExportMarkRow(
                rs.getObject("submission_id", UUID.class), rs.getString("roll_number"),
                rs.getString("name"), rs.getString("branch"),
                rs.getObject("year_of_study", Integer.class), rs.getString("section"),
                rs.getBigDecimal("total_marks"), rs.getBigDecimal("maximum_total"),
                rs.getString("question_label"), rs.getBigDecimal("marks"),
                nullableBoolean(rs, "counted")), examId);
    }

    private static Boolean nullableBoolean(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        boolean value = rs.getBoolean(column);
        return rs.wasNull() ? null : value;
    }

    record ExportSummary(UUID examId, long finalizedCount, long finalizedWithoutStudentCount,
                         long notFinalizedCount) {}

    record ExportMarkRow(UUID submissionId, String rollNumber, String name, String branch, Integer year,
                         String section, BigDecimal total, BigDecimal maximum, String question,
                         BigDecimal marks, Boolean counted) {}
}
