package com.answerscripts.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.answerscripts.marking.MarkingService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.answerscripts.user.UserManagementService;

class ReviewAssignmentRepositoryPostgresTest {

    @Test
    void postgresKeepsAssignmentHistoryAndEnforcesOneActiveAssignment() {
        String url = System.getenv().getOrDefault("PROCESSING_TEST_DB_URL", "jdbc:postgresql://localhost:5432/postgres");
        String username = System.getenv().getOrDefault("PROCESSING_TEST_DB_USERNAME", System.getProperty("user.name"));
        String password = System.getenv("PROCESSING_TEST_DB_PASSWORD");
        JdbcTemplate admin = new JdbcTemplate(dataSource(url, username, password));
        String schema = "review_assignments_test_" + UUID.randomUUID().toString().replace("-", "");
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
            ReviewAssignmentRepository repository = new ReviewAssignmentRepository(jdbc);
            UUID controllerId = addUser(jdbc, "controller", "EXAM_CONTROLLER", true);
            addUser(jdbc, "admin", "SUPER_ADMIN", true);
            UUID scannerId = addUser(jdbc, "scanner", "SCANNER", true);
            UUID facultyA = addUser(jdbc, "faculty-a", "FACULTY", true);
            UUID facultyB = addUser(jdbc, "faculty-b", "FACULTY", true);
            UUID disabledFaculty = addUser(jdbc, "faculty-disabled", "FACULTY", false);
            UUID examId = addExam(jdbc, controllerId);
            UUID readyOld = addSubmission(jdbc, examId, scannerId, controllerId, "ready-old", true,
                    Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 10, 0)));
            UUID readyAssigned = addSubmission(jdbc, examId, scannerId, controllerId, "ready-assigned", true,
                    Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 11, 0)));
            addSubmission(jdbc, examId, scannerId, controllerId, "not-marked", false,
                    Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 12, 0)));

            assertEquals(List.of(facultyA, facultyB), repository.enabledFaculty().stream()
                    .map(ReviewAssignmentRepository.FacultyRecord::id).toList());
            assertEquals(List.of(facultyA), repository.lockEnabledFacultyIds(List.of(facultyA, disabledFaculty)));

            var managedFaculty = new UserManagementService(jdbc, new BCryptPasswordEncoder()).createUser(
                    "admin", "managed-faculty", "Managed Faculty", "FACULTY", "temporary-password-38");
            assertEquals("FACULTY", managedFaculty.role());
            assertTrue(managedFaculty.mustChangePassword());
            assertEquals(List.of(readyOld, readyAssigned), repository.lockAssignableSubmissions(examId));
            assertEquals(2, repository.countAssignableSubmissions(examId));

            repository.insertAssignment(readyAssigned, facultyA, controllerId);
            assertEquals(1, repository.countMyReviews(facultyA));
            assertEquals(readyAssigned.toString(), repository.myReviews(facultyA, 50, 0).getFirst().submissionNumber());
            UUID initialRunId = jdbc.queryForObject(
                    "SELECT id FROM marking_runs WHERE submission_id = ? AND succeeded = TRUE",
                    UUID.class, readyAssigned);
            UUID assignmentId = jdbc.queryForObject(
                    "SELECT id FROM review_assignments WHERE submission_id = ? AND active = TRUE",
                    UUID.class, readyAssigned);
            jdbc.update("UPDATE review_assignments SET initial_marking_run_id = ?, opened_at = CURRENT_TIMESTAMP "
                    + "WHERE id = ?", initialRunId, assignmentId);
            // Exercise faculty review mark and audit persistence against PostgreSQL.
            FacultyReviewRepository facultyReviewRepository = new FacultyReviewRepository(jdbc);
            facultyReviewRepository.insertInitialMarks(readyAssigned, facultyA,
                    List.of(new FacultyReviewRepository.InitialReviewMark("Q1",
                            new java.math.BigDecimal("2"), new java.math.BigDecimal("5"))));
            assertEquals(List.of("Q1"), facultyReviewRepository.lockReviewMarks(readyAssigned).stream()
                    .map(FacultyReviewRepository.ReviewMark::questionLabel).toList());
            facultyReviewRepository.updateReviewMark(readyAssigned, "Q1", new java.math.BigDecimal("3"),
                    new java.math.BigDecimal("5"), facultyA);
            facultyReviewRepository.insertMarkChange(readyAssigned, "Q1",
                    new java.math.BigDecimal("2"), new java.math.BigDecimal("3"), new java.math.BigDecimal("5"),
                    null, facultyA);
            assertEquals(ReviewStatus.IN_REVIEW,
                    repository.myReviews(facultyA, 50, 0).getFirst().status());
            assertEquals(MarkSource.FACULTY, facultyReviewRepository.reviewMarks(readyAssigned).getFirst().source());
            assertEquals(new java.math.BigDecimal("3"),
                    facultyReviewRepository.reviewMarks(readyAssigned).getFirst().currentMarks());
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM mark_changes WHERE submission_id = ?",
                    Integer.class, readyAssigned));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                    "UPDATE review_marks SET current_marks = 6 WHERE submission_id = ? AND question_label = 'Q1'",
                    readyAssigned));
            assertNull(jdbc.queryForObject("SELECT reason FROM mark_changes WHERE submission_id = ?",
                    String.class, readyAssigned));
            assertEquals(1, jdbc.update("UPDATE mark_changes SET reason = '' WHERE submission_id = ?",
                    readyAssigned));
            assertEquals(1, jdbc.update("UPDATE mark_changes SET reason = NULL WHERE submission_id = ?",
                    readyAssigned));
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                    INSERT INTO mark_changes
                        (submission_id, question_label, old_marks, new_marks, maximum_marks, reason, changed_by)
                    VALUES (?, 'Q1', 2, 6, 5, 'Out of range', ?)
                    """, readyAssigned, facultyA));
            assertEquals(List.of(readyOld), repository.lockAssignableSubmissions(examId));
            assertEquals(1, repository.countAssignableSubmissions(examId));
            assertThrows(DataIntegrityViolationException.class,
                    () -> repository.insertAssignment(readyAssigned, facultyB, controllerId));

            ReviewAssignmentRepository.ActiveAssignment old = repository.lockActiveAssignment(readyAssigned);
            assertNotNull(old);
            assertEquals(facultyA, old.facultyId());
            assertTrue(repository.deactivateAssignment(old.id()));
            repository.insertReassignment(readyAssigned, facultyB, controllerId, old.id());

            assertEquals(2, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM review_assignments WHERE submission_id = ?", Integer.class, readyAssigned));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM review_assignments WHERE submission_id = ? AND active = TRUE",
                    Integer.class, readyAssigned));
            assertEquals(facultyB, repository.activeAssignment(readyAssigned).facultyId());
            assertEquals(ReviewStatus.IN_REVIEW,
                    repository.myReviews(facultyB, 50, 0).getFirst().status());
            assertEquals(initialRunId, jdbc.queryForObject(
                    "SELECT initial_marking_run_id FROM review_assignments WHERE submission_id = ? AND active = TRUE",
                    UUID.class, readyAssigned));
            FinalMarksRepository finalMarksRepository = new FinalMarksRepository(jdbc);
            finalMarksRepository.insertFinalMarks(readyAssigned, facultyB,
                    List.of(new FinalMarksRepository.FinalMark("Q1", new java.math.BigDecimal("3"),
                            new java.math.BigDecimal("5"), true)));
            finalMarksRepository.insertFinalTotal(readyAssigned, new java.math.BigDecimal("3"),
                    new java.math.BigDecimal("5"), "Q1 (5 marks)", facultyB);
            assertTrue(finalMarksRepository.isFinalized(readyAssigned));
            assertEquals(ReviewStatus.FINALIZED,
                    repository.myReviews(facultyB, 50, 0).getFirst().status());
            assertEquals(ReviewStatus.FINALIZED, repository.activeAssignments(examId, 50, 0).getFirst().status());
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                    UPDATE final_marks SET marks = 6 WHERE submission_id = ? AND question_label = 'Q1'
                    """, readyAssigned));
            FinalMarksRepository.FinalTotal approved = finalMarksRepository.lockFinalTotal(readyAssigned);
            assertEquals("Q1 (5 marks)", approved.rubricText());
            finalMarksRepository.updateFinalMark(readyAssigned, "Q1", new java.math.BigDecimal("4"), controllerId);
            facultyReviewRepository.insertMarkChange(readyAssigned, "Q1", new java.math.BigDecimal("3"),
                    new java.math.BigDecimal("4"), new java.math.BigDecimal("5"),
                    "Corrected after approval", controllerId);
            finalMarksRepository.updateFinalTotal(readyAssigned, new java.math.BigDecimal("4"),
                    new java.math.BigDecimal("5"), controllerId);
            assertEquals(new java.math.BigDecimal("4"),
                    finalMarksRepository.finalMarks(readyAssigned).getFirst().marks());
            assertEquals(2, finalMarksRepository.changes(readyAssigned).size());
            assertEquals(0, repository.countMyReviews(facultyA));
            assertEquals(1, repository.countMyReviews(facultyB));
            assertEquals(controllerId, jdbc.queryForObject(
                    "SELECT assigned_by FROM review_assignments WHERE submission_id = ? AND active = TRUE",
                    UUID.class, readyAssigned));
            List<Map<String, Object>> assignmentAudit = jdbc.queryForList("""
                    SELECT assigned_by, assigned_at FROM review_assignments
                    WHERE submission_id = ? ORDER BY assigned_at, id
                    """, readyAssigned);
            assertEquals(2, assignmentAudit.size());
            assertTrue(assignmentAudit.stream().allMatch(row ->
                    controllerId.equals(row.get("assigned_by")) && row.get("assigned_at") != null));
            List<Map<String, Object>> markChangeAudit = jdbc.queryForList("""
                    SELECT reason, changed_by, changed_at FROM mark_changes WHERE submission_id = ?
                    """, readyAssigned);
            assertEquals(2, markChangeAudit.size());
            assertTrue(markChangeAudit.stream().anyMatch(row ->
                    facultyA.equals(row.get("changed_by")) && row.get("changed_at") != null
                            && row.get("reason") == null));
            assertTrue(markChangeAudit.stream().anyMatch(row ->
                    controllerId.equals(row.get("changed_by")) && row.get("changed_at") != null
                            && "Corrected after approval".equals(row.get("reason"))));
            assertTrue(repository.lockExam(examId));
            assertTrue(repository.lockSubmissionInExam(readyOld, examId));
            assertFalse(repository.lockSubmissionInExam(readyOld, UUID.randomUUID()));
        } finally {
            admin.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private UUID addUser(JdbcTemplate jdbc, String username, String role, boolean enabled) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, username, password_hash, enabled, display_name, role)
                VALUES (?, ?, 'unused-test-hash', ?, ?, ?)
                """, id, username, enabled, username, role);
        return id;
    }

    private UUID addExam(JdbcTemplate jdbc, UUID creatorId) {
        UUID examId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO exams (id, name, subject_name, branch, year, exam_date, created_by)
                VALUES (?, 'Exam', 'Subject', 'CSE', 1, CURRENT_DATE, ?)
                """, examId, creatorId);
        jdbc.update("""
                INSERT INTO question_papers (id, uploader_username, stored_filename, display_filename,
                    content_type, exam_id)
                VALUES (?, 'controller', ?, 'paper.pdf', 'application/pdf', ?)
                """, UUID.randomUUID(), UUID.randomUUID() + ".pdf", examId);
        return examId;
    }

    private UUID addSubmission(JdbcTemplate jdbc, UUID examId, UUID scannerId, UUID controllerId,
                               String label, boolean marked, Timestamp createdAt) {
        UUID submissionId = UUID.randomUUID();
        UUID paperId = jdbc.queryForObject(
                "SELECT id FROM question_papers WHERE exam_id = ?", UUID.class, examId);
        jdbc.update("""
                INSERT INTO answer_submissions (id, exam_id, question_paper_id, scanner_user_id, created_at)
                VALUES (?, ?, ?, ?, ?)
                """, submissionId, examId, paperId, scannerId, createdAt);
        if (marked) {
            UUID readingRun = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO transcription_runs (id, submission_id, provider, model_name, succeeded)
                    VALUES (?, ?, 'test', 'test-model', TRUE)
                    """, readingRun, submissionId);
            jdbc.update("""
                    INSERT INTO marking_runs (id, submission_id, reading_run_id, question_paper_id,
                        provider, model_name, succeeded)
                    VALUES (?, ?, ?, ?, 'test', 'test-model', TRUE)
                    """, UUID.randomUUID(), submissionId, readingRun, paperId);
        }
        return submissionId;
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
