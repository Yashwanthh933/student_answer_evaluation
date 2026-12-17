package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class RollCallRepositoryPostgresTest {

    @Test
    void postgresBuildsRollCallForMissingDuplicateUnlinkedAndOutsideStudents() {
        String url = System.getenv().getOrDefault("PROCESSING_TEST_DB_URL", "jdbc:postgresql://localhost:5432/postgres");
        String username = System.getenv().getOrDefault("PROCESSING_TEST_DB_USERNAME", System.getProperty("user.name"));
        String password = System.getenv("PROCESSING_TEST_DB_PASSWORD");
        JdbcTemplate admin = new JdbcTemplate(dataSource(url, username, password));
        String schema = "roll_call_test_" + UUID.randomUUID().toString().replace("-", "");
        admin.execute("CREATE SCHEMA " + schema);
        try {
            Flyway.configure().dataSource(url, username, password).schemas(schema).defaultSchema(schema)
                    .createSchemas(false).locations("classpath:db/migration").load().migrate();
            JdbcTemplate jdbc = new JdbcTemplate(dataSource(withSchema(url, schema), username, password));
            UUID controller = addUser(jdbc, "controller", "EXAM_CONTROLLER");
            UUID scanner = addUser(jdbc, "scanner", "SCANNER");
            UUID examId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO exams (id, name, subject_name, branch, year, exam_date, created_by)
                    VALUES (?, 'Midterm', 'Math', 'CSE', 1, CURRENT_DATE, ?)
                    """, examId, controller);
            UUID paperId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO question_papers (id, uploader_username, stored_filename, display_filename,
                        content_type, exam_id)
                    VALUES (?, 'controller', ?, 'paper.pdf', 'application/pdf', ?)
                    """, paperId, UUID.randomUUID() + ".pdf", examId);

            UUID expectedReceived = addStudent(jdbc, "R01", "A One", "CSE", 1);
            UUID expectedMissing = addStudent(jdbc, "R02", "A Missing", "CSE", 1);
            UUID expectedDuplicate = addStudent(jdbc, "R03", "A Duplicate", "CSE", 1);
            UUID outsideBranch = addStudent(jdbc, "R04", "B Branch", "ECE", 1);
            UUID outsideYear = addStudent(jdbc, "R05", "B Year", "CSE", 2);
            UUID unknownYear = addStudent(jdbc, "R06", "B Unknown", "CSE", null);
            UUID unrelated = addStudent(jdbc, "R07", "Other Student", "ECE", 2);

            addSubmission(jdbc, examId, paperId, scanner, expectedReceived, Instant.parse("2026-01-01T10:00:00Z"));
            UUID duplicateFirst = addSubmission(jdbc, examId, paperId, scanner, expectedDuplicate,
                    Instant.parse("2026-01-01T10:01:00Z"));
            UUID duplicateSecond = addSubmission(jdbc, examId, paperId, scanner, expectedDuplicate,
                    Instant.parse("2026-01-01T10:02:00Z"));
            addSubmission(jdbc, examId, paperId, scanner, outsideBranch, Instant.parse("2026-01-01T10:03:00Z"));
            addSubmission(jdbc, examId, paperId, scanner, outsideYear, Instant.parse("2026-01-01T10:04:00Z"));
            addSubmission(jdbc, examId, paperId, scanner, unknownYear, Instant.parse("2026-01-01T10:05:00Z"));
            addSubmission(jdbc, examId, paperId, scanner, null, Instant.parse("2026-01-01T10:06:00Z"));

            RollCallService service = new RollCallService(new RollCallRepository(jdbc), new RollCallSettings(2));
            RollCallService.RollCallView page = service.rollCall(examId, 0);

            assertEquals(3L, page.expectedCount());
            assertEquals(6L, page.receivedCount());
            assertEquals(1L, page.missingStudents().totalCount());
            assertEquals("R02", page.missingStudents().items().getFirst().rollNumber());
            assertEquals(1L, page.duplicates().totalCount());
            assertEquals(2L, page.duplicates().items().getFirst().submissionCount());
            assertEquals(duplicateFirst, page.duplicates().items().getFirst().firstSubmissionId());
            assertEquals(duplicateSecond, page.duplicates().items().getFirst().secondSubmissionId());
            assertEquals(1L, page.unlinkedSubmissions().totalCount());
            assertEquals(3L, page.outsideStudents().totalCount());
            assertEquals(2, page.outsideStudents().items().size());
            assertEquals("R04", page.outsideStudents().items().getFirst().student().rollNumber());

            RollCallService.RollCallView secondPage = service.rollCall(examId, 1);
            assertEquals(1, secondPage.outsideStudents().items().size());
            assertEquals("R06", secondPage.outsideStudents().items().getFirst().student().rollNumber());
            assertTrue(secondPage.outsideStudents().items().getFirst().student().yearOfStudy() == null);
            assertEquals("R02", service.studentForExam(examId, expectedMissing).rollNumber());
            assertEquals("R04", service.studentForExam(examId, outsideBranch).rollNumber());
            org.springframework.web.server.ResponseStatusException error = org.junit.jupiter.api.Assertions
                    .assertThrows(org.springframework.web.server.ResponseStatusException.class,
                            () -> service.studentForExam(examId, unrelated));
            assertEquals(org.springframework.http.HttpStatus.NOT_FOUND, error.getStatusCode());
        } finally {
            admin.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private UUID addUser(JdbcTemplate jdbc, String username, String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, username, password_hash, enabled, display_name, role)
                VALUES (?, ?, 'unused-test-hash', TRUE, ?, ?)
                """, id, username, username, role);
        return id;
    }

    private UUID addStudent(JdbcTemplate jdbc, String roll, String name, String branch, Integer year) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO students (id, roll_number, name, branch, year_of_study, section)
                VALUES (?, ?, ?, ?, ?, 'A')
                """, id, roll, name, branch, year);
        return id;
    }

    private UUID addSubmission(JdbcTemplate jdbc, UUID examId, UUID paperId, UUID scannerId,
                               UUID studentId, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO answer_submissions (id, exam_id, question_paper_id, scanner_user_id, student_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, examId, paperId, scannerId, studentId, Timestamp.from(createdAt));
        return id;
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
