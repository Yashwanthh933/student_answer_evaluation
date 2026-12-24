package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class ExamCatalogMigrationPostgresTest {

    @Test
    void migrationPreservesOldExamNamesAndDefaultsThemToR25() {
        String url = System.getenv().getOrDefault("PROCESSING_TEST_DB_URL", "jdbc:postgresql://localhost:5432/postgres");
        String username = System.getenv().getOrDefault("PROCESSING_TEST_DB_USERNAME", System.getProperty("user.name"));
        String password = System.getenv("PROCESSING_TEST_DB_PASSWORD");
        JdbcTemplate admin = new JdbcTemplate(dataSource(url, username, password));
        String schema = "exam_catalog_migration_test_" + UUID.randomUUID().toString().replace("-", "");
        admin.execute("CREATE SCHEMA " + schema);
        try {
            migrate(url, username, password, schema, MigrationVersion.fromVersion("29"));
            JdbcTemplate jdbc = new JdbcTemplate(dataSource(withSchema(url, schema), username, password));
            UUID creatorId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO users (id, username, password_hash, enabled, display_name, role)
                    VALUES (?, 'exam_migration', 'unused-test-hash', TRUE, 'Exam migration', 'EXAM_CONTROLLER')
                    """, creatorId);
            UUID knownType = insertExam(jdbc, creatorId, "Mid Term 1");
            UUID legacyType = insertExam(jdbc, creatorId, "Practical assessment");

            migrate(url, username, password, schema, null);

            assertEquals("MID_TERM_1", jdbc.queryForObject(
                    "SELECT exam_type FROM exams WHERE id = ?", String.class, knownType));
            assertEquals("LEGACY", jdbc.queryForObject(
                    "SELECT exam_type FROM exams WHERE id = ?", String.class, legacyType));
            assertEquals("R25", jdbc.queryForObject(
                    "SELECT regulation FROM exams WHERE id = ?", String.class, legacyType));
            assertEquals("2025-2026", jdbc.queryForObject(
                    "SELECT academic_year FROM exams WHERE id = ?", String.class, knownType));

            insertMappedExam(jdbc, creatorId, "subject-math");
            assertThrows(DataAccessException.class, () -> insertMappedExam(jdbc, creatorId, "subject-math"));
            insertMappedExam(jdbc, creatorId, "subject-physics");
            assertThrows(DataAccessException.class, () -> jdbc.update("""
                    INSERT INTO exams (name, subject_name, branch, year, exam_date, created_by, regulation)
                    VALUES ('Invalid regulation', 'Subject', 'CSE', 1, CURRENT_DATE, ?, 'R99')
                    """, creatorId));
            assertThrows(DataAccessException.class, () -> jdbc.update("""
                    INSERT INTO exams (name, subject_name, subject_mapping_id, branch, year, semester,
                                       academic_year, exam_date, created_by, regulation)
                    VALUES ('Invalid academic year', 'Subject', 'subject-invalid', 'CSE', 1, 1,
                            '2025-2027', CURRENT_DATE, ?, 'R23')
                    """, creatorId));
        } finally {
            admin.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private UUID insertExam(JdbcTemplate jdbc, UUID creatorId, String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO exams (id, name, subject_name, branch, year, exam_date, created_by)
                VALUES (?, ?, 'Subject', 'CSE', 1, DATE '2025-06-15', ?)
                """, id, name, creatorId);
        return id;
    }

    private void insertMappedExam(JdbcTemplate jdbc, UUID creatorId, String subjectMappingId) {
        jdbc.update("""
                INSERT INTO exams (name, subject_name, subject_mapping_id, course_code, branch, year, semester,
                                   academic_year, exam_date, created_by, exam_type, regulation)
                VALUES ('Mid Term 1', 'Subject', ?, 'SUB101', 'CSE', 1, 1,
                        '2026-2027', DATE '2026-09-15', ?, 'MID_TERM_1', 'R23')
                """, subjectMappingId, creatorId);
    }

    private void migrate(String url, String username, String password, String schema, MigrationVersion target) {
        var configuration = Flyway.configure().dataSource(url, username, password).schemas(schema)
                .defaultSchema(schema).createSchemas(false).locations("classpath:db/migration");
        if (target != null) configuration.target(target);
        configuration.load().migrate();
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
