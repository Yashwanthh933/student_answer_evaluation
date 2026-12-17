package com.answerscripts.marking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class ChoiceRuleRepositoryPostgresTest {

    @Test
    void choiceRulesKeepTheirCreatorAndRecordEachUpdateInPostgres() {
        String url = System.getenv().getOrDefault("PROCESSING_TEST_DB_URL", "jdbc:postgresql://localhost:5432/postgres");
        String username = System.getenv().getOrDefault("PROCESSING_TEST_DB_USERNAME", System.getProperty("user.name"));
        String password = System.getenv("PROCESSING_TEST_DB_PASSWORD");
        JdbcTemplate admin = new JdbcTemplate(dataSource(url, username, password));
        String schema = "choice_rules_test_" + UUID.randomUUID().toString().replace("-", "");
        admin.execute("CREATE SCHEMA " + schema);
        try {
            Flyway.configure()
                    .dataSource(url, username, password)
                    .schemas(schema)
                    .defaultSchema(schema)
                    .createSchemas(false)
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();
            JdbcTemplate jdbc = new JdbcTemplate(dataSource(withSchema(url, schema), username, password));
            ChoiceRuleRepository repository = new ChoiceRuleRepository(jdbc);
            UUID creatorId = addUser(jdbc, "choice_creator");
            UUID updaterId = addUser(jdbc, "choice_updater");
            UUID examId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO exams (id, name, subject_name, branch, year, exam_date, created_by)
                    VALUES (?, 'Test exam', 'Test subject', 'CSE', 1, CURRENT_DATE, ?)
                    """, examId, creatorId);

            repository.save(examId, "Q2, Q3: best 1", creatorId);
            var initial = repository.examRules(examId);
            var initialAudit = jdbc.queryForMap(
                    "SELECT created_by, updated_by, created_at, updated_at FROM exam_choice_rules WHERE exam_id = ?",
                    examId);
            repository.save(examId, "Q11a, Q11b: first 1", updaterId);
            var updated = repository.examRules(examId);
            var updatedAudit = jdbc.queryForMap(
                    "SELECT created_by, updated_by, created_at, updated_at FROM exam_choice_rules WHERE exam_id = ?",
                    examId);

            assertEquals("Q2, Q3: best 1", initial.rulesText());
            assertEquals("Q11a, Q11b: first 1", updated.rulesText());
            assertEquals(1L, repository.listExamRules().stream()
                    .filter(row -> row.examId().equals(examId)).count());
            assertEquals(creatorId, initialAudit.get("created_by"));
            assertEquals(creatorId, updatedAudit.get("created_by"));
            assertEquals(updaterId, updatedAudit.get("updated_by"));
            assertEquals(initialAudit.get("created_at"), updatedAudit.get("created_at"));
            assertNotNull(initialAudit.get("created_at"));
            assertNotNull(updatedAudit.get("updated_at"));
        } finally {
            admin.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private UUID addUser(JdbcTemplate jdbc, String username) {
        UUID userId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, username, password_hash, enabled, display_name, role)
                VALUES (?, ?, 'unused-test-hash', TRUE, ?, 'EXAM_CONTROLLER')
                """, userId, username, username);
        return userId;
    }

    private DriverManagerDataSource dataSource(String url, String username, String password) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(url);
        dataSource.setUsername(username);
        if (password != null) dataSource.setPassword(password);
        return dataSource;
    }

    private String withSchema(String url, String schema) {
        return url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
    }
}
