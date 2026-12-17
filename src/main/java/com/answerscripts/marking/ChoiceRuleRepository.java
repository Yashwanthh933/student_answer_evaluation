package com.answerscripts.marking;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ChoiceRuleRepository {

    private final JdbcTemplate jdbc;

    ChoiceRuleRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    List<ExamRuleRow> listExamRules() {
        return jdbc.query("""
                SELECT e.id, e.name, r.rubric_text, rules.rules_text
                FROM exams e
                LEFT JOIN exam_rubrics r ON r.exam_id = e.id
                LEFT JOIN exam_choice_rules rules ON rules.exam_id = e.id
                ORDER BY e.exam_date DESC, e.name, e.branch, e.year
                """, (rs, row) -> new ExamRuleRow(
                rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("rubric_text"), rs.getString("rules_text")));
    }

    ExamRuleRow examRules(UUID examId) {
        List<ExamRuleRow> rows = jdbc.query("""
                SELECT e.id, e.name, r.rubric_text, rules.rules_text
                FROM exams e
                LEFT JOIN exam_rubrics r ON r.exam_id = e.id
                LEFT JOIN exam_choice_rules rules ON rules.exam_id = e.id
                WHERE e.id = ?
                """, (rs, row) -> new ExamRuleRow(
                rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getString("rubric_text"), rs.getString("rules_text")), examId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    boolean examExists(UUID examId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM exams WHERE id = ?)", Boolean.class, examId));
    }

    UUID enabledUserId(String username) {
        List<UUID> ids = jdbc.query(
                "SELECT id FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), username);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    String rulesText(UUID examId) {
        List<String> texts = jdbc.query(
                "SELECT rules_text FROM exam_choice_rules WHERE exam_id = ?",
                (rs, row) -> rs.getString("rules_text"), examId);
        return texts.isEmpty() ? "" : texts.getFirst();
    }

    void save(UUID examId, String rulesText, UUID actorId) {
        jdbc.update("""
                INSERT INTO exam_choice_rules (exam_id, rules_text, created_by, updated_by)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (exam_id) DO UPDATE
                SET rules_text = EXCLUDED.rules_text,
                    updated_by = EXCLUDED.updated_by,
                    updated_at = CURRENT_TIMESTAMP
                """, examId, rulesText, actorId, actorId);
    }

    record ExamRuleRow(UUID examId, String examName, String rubricText, String rulesText) {}
}
