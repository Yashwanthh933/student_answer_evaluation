package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.UUID;

import com.answerscripts.rubric.RubricService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class ExamFinalMarksExportRepositoryPostgresTest {

    @Test
    void postgresExportIncludesOnlyLinkedFinalizedSubmissionsAndUsesRubricOrder() {
        String url = System.getenv().getOrDefault("PROCESSING_TEST_DB_URL", "jdbc:postgresql://localhost:5432/postgres");
        String username = System.getenv().getOrDefault("PROCESSING_TEST_DB_USERNAME", System.getProperty("user.name"));
        String password = System.getenv("PROCESSING_TEST_DB_PASSWORD");
        JdbcTemplate admin = new JdbcTemplate(dataSource(url, username, password));
        String schema = "final_marks_export_test_" + UUID.randomUUID().toString().replace("-", "");
        admin.execute("CREATE SCHEMA " + schema);
        try {
            Flyway.configure().dataSource(url, username, password).schemas(schema).defaultSchema(schema)
                    .createSchemas(false).locations("classpath:db/migration").load().migrate();
            JdbcTemplate jdbc = new JdbcTemplate(dataSource(withSchema(url, schema), username, password));
            UUID controller = addUser(jdbc, "controller", "EXAM_CONTROLLER");
            UUID faculty = addUser(jdbc, "faculty", "FACULTY");
            UUID scanner = addUser(jdbc, "scanner", "SCANNER");
            UUID examId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO exams (id, name, subject_name, branch, year, exam_date, created_by)
                    VALUES (?, 'Midterm', 'Math', 'CSE', 1, CURRENT_DATE, ?)
                    """, examId, controller);

            UUID linkedStudent = addStudent(jdbc, "R01", "Alpha, \"One\"", "CSE", 1, "A");
            UUID linkedSubmission = addSubmission(jdbc, examId, scanner, linkedStudent);
            addFinalResult(jdbc, linkedSubmission, faculty, "Q1 (2 marks)\nQ2 (3 marks)", "2", "5");

            UUID omittedStudent = addStudent(jdbc, "R02", "No Link", "CSE", 1, "B");
            UUID unlinkedStudentSubmission = addSubmission(jdbc, examId, scanner, null);
            addFinalResult(jdbc, unlinkedStudentSubmission, faculty, "Q1 (2 marks)\nQ2 (3 marks)", "3", "5");
            addSubmission(jdbc, examId, scanner, omittedStudent);

            ExamFinalMarksExportService service = new ExamFinalMarksExportService(
                    new ExamFinalMarksExportRepository(jdbc), new RubricService(jdbc));
            ExamFinalMarksExportService.ExportSummaryView summary = service.summaries().stream()
                    .filter(item -> item.examId().equals(examId)).findFirst().orElseThrow();
            String csv = new String(service.export(examId).content(), java.nio.charset.StandardCharsets.UTF_8);

            assertEquals(2, summary.finalizedCount());
            assertEquals(1, summary.finalizedWithoutStudentCount());
            assertEquals(1, summary.notFinalizedCount());
            assertTrue(csv.startsWith("\"Roll number\",\"Name\",\"Branch\",\"Year\",\"Section\",\"Total\",\"Maximum total\",\"Q1\",\"Q2\",\"Not counted\"\r\n"));
            assertTrue(csv.contains("\"R01\",\"Alpha, \"\"One\"\"\",\"CSE\",\"1\",\"A\",\"2\",\"5\",\"2\",\"1\",\"Q2\""));
            assertFalse(csv.contains("R02"));
            assertEquals(2, csv.lines().count());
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

    private UUID addStudent(JdbcTemplate jdbc, String roll, String name, String branch, Integer year, String section) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO students (id, roll_number, name, branch, year_of_study, section)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, roll, name, branch, year, section);
        return id;
    }

    private UUID addSubmission(JdbcTemplate jdbc, UUID examId, UUID scannerId, UUID studentId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO answer_submissions (id, exam_id, scanner_user_id, student_id)
                VALUES (?, ?, ?, ?)
                """, id, examId, scannerId, studentId);
        return id;
    }

    private void addFinalResult(
            JdbcTemplate jdbc, UUID submissionId, UUID facultyId, String rubricText, String total, String maximum) {
        for (String question : new String[] { "Q1", "Q2" }) {
            BigDecimalValues values = question.equals("Q1")
                    ? new BigDecimalValues("2", "2", true)
                    : new BigDecimalValues("1", "3", false);
            jdbc.update("""
                    INSERT INTO review_marks (submission_id, question_label, current_marks, maximum_marks,
                        source, created_by, updated_by)
                    VALUES (?, ?, ?, ?, 'FACULTY', ?, ?)
                    """, submissionId, question, values.marks(), values.maximum(), facultyId, facultyId);
            jdbc.update("""
                    INSERT INTO final_marks (submission_id, question_label, marks, maximum_marks, counted,
                        created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, submissionId, question, values.marks(), values.maximum(), values.counted(),
                    facultyId, facultyId);
        }
        jdbc.update("""
                INSERT INTO final_totals (submission_id, total_marks, maximum_total, rubric_text, approved_by, updated_by)
                VALUES (?, ?, ?, ?, ?, ?)
                """, submissionId, new BigDecimal(total), new BigDecimal(maximum), rubricText, facultyId, facultyId);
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

    private record BigDecimalValues(BigDecimal marks, BigDecimal maximum, boolean counted) {
        private BigDecimalValues(String marks, String maximum, boolean counted) {
            this(new BigDecimal(marks), new BigDecimal(maximum), counted);
        }
    }
}
