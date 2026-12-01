package com.answerscripts.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.dao.DataIntegrityViolationException;
import com.answerscripts.submission.SubmissionBrowseService;
import com.answerscripts.submission.SubmissionProcessingStage;
import com.answerscripts.submission.SubmissionProcessingState;

class ProcessingJobRepositoryPostgresTest {

    @Test
    void postgresEnforcesActiveJobUniquenessClaimsAndStaleRecovery() {
        String url = System.getenv().getOrDefault("PROCESSING_TEST_DB_URL", "jdbc:postgresql://localhost:5432/postgres");
        String username = System.getenv().getOrDefault("PROCESSING_TEST_DB_USERNAME", System.getProperty("user.name"));
        String password = System.getenv("PROCESSING_TEST_DB_PASSWORD");
        DriverManagerDataSource adminDataSource = dataSource(url, username, password);
        JdbcTemplate admin = new JdbcTemplate(adminDataSource);
        String schema = "processing_test_" + UUID.randomUUID().toString().replace("-", "");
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
            ProcessingJobRepository repository = new ProcessingJobRepository(jdbc);
            UUID userId = UUID.randomUUID();
            UUID submissionId = UUID.randomUUID();
            addBaseRecords(jdbc, userId, submissionId, "controller");

            UUID jobId = UUID.randomUUID();
            assertEquals(jobId, repository.insertReadJob(jobId, submissionId, userId));
            assertNull(repository.insertReadJob(UUID.randomUUID(), submissionId, userId));
            ProcessingJobRepository.ClaimedJob firstAttempt = repository.claimNextJob();
            assertEquals(jobId, firstAttempt.id());
            assertEquals(1, firstAttempt.attempts());
            repository.saveModelSnapshot(jobId, "openai", "model-a", "https://provider.invalid",
                    "OPENAI_API_KEY", true);
            repository.saveModelSnapshot(jobId, "google", "model-b", "https://other.invalid",
                    "GEMINI_API_KEY", true);
            assertEquals("model-a", repository.modelForJob(jobId).modelName());
            assertNull(repository.claimNextJob());

            jdbc.update("UPDATE processing_jobs SET started_at = CURRENT_TIMESTAMP - INTERVAL '16 minutes' WHERE id = ?", jobId);
            assertEquals(1, repository.recoverStuckJobs(15 * 60, 3));
            ProcessingJobRepository.ClaimedJob secondAttempt = repository.claimNextJob();
            assertEquals(2, secondAttempt.attempts());
            repository.retry(jobId, secondAttempt.attempts(), 60);
            assertEquals(ProcessingJobStatus.QUEUED, repository.job(jobId).status());
            assertTrue(jdbc.queryForObject(
                    "SELECT run_after > CURRENT_TIMESTAMP FROM processing_jobs WHERE id = ?", Boolean.class, jobId));

            jdbc.update("UPDATE processing_jobs SET status = ?, started_at = CURRENT_TIMESTAMP - INTERVAL '16 minutes', attempts = 3 WHERE id = ?",
                    ProcessingJobStatus.RUNNING.name(), jobId);
            assertEquals(1, repository.recoverStuckJobs(15 * 60, 3));
            assertEquals(ProcessingJobStatus.FAILED, repository.job(jobId).status());
            assertFalse(repository.job(jobId).failureReason().isBlank());
            repository.finish(jobId, firstAttempt.attempts(), ProcessingJobStatus.SUCCEEDED, null, null, null);
            assertEquals(ProcessingJobStatus.FAILED, repository.job(jobId).status());

            UUID secondSubmission = UUID.randomUUID();
            addBaseRecords(jdbc, userId, secondSubmission, "controller");
            UUID successJobId = UUID.randomUUID();
            repository.insertReadJob(successJobId, secondSubmission, userId);
            ProcessingJobRepository.ClaimedJob claimed = repository.claimNextJob();
            assertEquals(1, claimed.attempts());
            UUID runId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO transcription_runs (id, submission_id, processing_job_id, provider, model_name, succeeded)
                    VALUES (?, ?, ?, 'openai', 'test-model', TRUE)
                    """, runId, secondSubmission, successJobId);
            repository.finish(successJobId, claimed.attempts(), ProcessingJobStatus.RUNNING.succeed(), runId, null, null);
            assertEquals(ProcessingJobStatus.SUCCEEDED, repository.job(successJobId).status());
            assertEquals(runId, repository.job(successJobId).resultRunId());

            UUID markingSubmission = UUID.randomUUID();
            UUID examId = addBaseRecords(jdbc, userId, markingSubmission, "controller");
            UUID paperId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO question_papers (id, uploader_username, stored_filename, display_filename,
                        content_type, exam_id)
                    VALUES (?, 'controller', ?, 'test-paper.pdf', 'application/pdf', ?)
                    """, paperId, UUID.randomUUID() + ".pdf", examId);
            jdbc.update("UPDATE answer_submissions SET question_paper_id = ? WHERE id = ?", paperId, markingSubmission);
            UUID readingRunId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO transcription_runs (id, submission_id, provider, model_name, succeeded)
                    VALUES (?, ?, 'openai', 'test-model', TRUE)
                    """, readingRunId, markingSubmission);
            UUID markJobId = UUID.randomUUID();
            assertEquals(markJobId, repository.insertMarkJob(markJobId, markingSubmission,
                    ProcessingMarkMode.NO_RUBRIC, paperId, userId, ProcessingJobStatus.QUEUED, null));
            assertNull(repository.insertMarkJob(UUID.randomUUID(), markingSubmission,
                    ProcessingMarkMode.RUBRIC, paperId, userId, ProcessingJobStatus.QUEUED, null));
            ProcessingJobRepository.ClaimedJob markJob = repository.claimNextJob();
            assertEquals(markJobId, markJob.id());
            assertEquals(ProcessingJobType.MARK, markJob.type());
            assertEquals(ProcessingMarkMode.NO_RUBRIC, markJob.markMode());
            assertEquals(paperId, markJob.questionPaperId());
            UUID markingRunId = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO marking_runs (id, submission_id, reading_run_id, question_paper_id,
                        provider, model_name, run_type, processing_job_id, succeeded)
                    VALUES (?, ?, ?, ?, 'openai', 'test-model', 'no-rubric', ?, TRUE)
                    """, markingRunId, markingSubmission, readingRunId, paperId, markJobId);
            repository.finish(markJobId, markJob.attempts(), ProcessingJobStatus.RUNNING.succeed(),
                    null, markingRunId, null);
            assertEquals(markingRunId, repository.job(markJobId).markingResultRunId());
            assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                    INSERT INTO marking_runs (id, submission_id, reading_run_id, question_paper_id,
                        provider, model_name, run_type, processing_job_id)
                    VALUES (?, ?, ?, ?, 'openai', 'test-model', 'no-rubric', ?)
                    """, UUID.randomUUID(), markingSubmission, readingRunId, paperId, markJobId));

            jdbc.update("INSERT INTO exam_rubrics (exam_id, rubric_text, updated_by) VALUES (?, ?, ?)",
                    examId, "Q1 (1 mark)", userId);
            UUID automaticSubmission = UUID.randomUUID();
            addBaseRecords(jdbc, userId, automaticSubmission, "controller");
            jdbc.update("UPDATE answer_submissions SET question_paper_id = ? WHERE id = ?",
                    paperId, automaticSubmission);
            UUID firstStudentId = addStudent(jdbc, "R25AUTO001");
            jdbc.update("UPDATE answer_submissions SET student_id = ?, status = 'IDENTIFIED' WHERE id = ?",
                    firstStudentId, automaticSubmission);
            queueAndFinishReading(repository, jdbc, automaticSubmission, null);
            UUID automaticMarkJob = UUID.randomUUID();
            assertEquals(automaticMarkJob,
                    repository.queueRubricMarkIfPresent(automaticMarkJob, automaticSubmission));
            ProcessingJobRepository.JobRecord automaticMark = repository.job(automaticMarkJob);
            assertEquals(ProcessingJobType.MARK, automaticMark.type());
            assertEquals(ProcessingMarkMode.RUBRIC, automaticMark.markMode());
            assertEquals(ProcessingJobStatus.QUEUED, automaticMark.status());
            assertEquals(paperId, automaticMark.questionPaperId());
            assertNull(automaticMark.queuedBy());

            SubmissionBrowseService browseService = new SubmissionBrowseService(jdbc);
            var queuedRow = browseService.list(null, null, null, null, null, null, null, null, null)
                    .stream().filter(row -> row.submissionId().equals(automaticSubmission)).findFirst().orElseThrow();
            assertEquals(SubmissionProcessingStage.READ, queuedRow.processingStage());
            assertEquals(SubmissionProcessingState.QUEUED, queuedRow.processingState());

            jdbc.update("UPDATE processing_jobs SET status = 'FAILED', failure_reason = 'Plain failure reason', "
                    + "finished_at = CURRENT_TIMESTAMP WHERE id = ?", automaticMarkJob);
            jdbc.update("UPDATE processing_jobs SET model_provider = 'openai', model_name = 'failed-model', "
                            + "model_endpoint = 'https://provider.invalid', model_api_key_env = 'OPENAI_API_KEY', "
                            + "model_can_read_images = TRUE WHERE id = ?",
                    automaticMarkJob);
            var failedRow = browseService.list(null, null, null, null, null, null, null, null, null)
                    .stream().filter(row -> row.submissionId().equals(automaticSubmission)).findFirst().orElseThrow();
            assertEquals(SubmissionProcessingState.FAILED, failedRow.processingState());
            assertEquals("Plain failure reason", failedRow.processingFailureReason());

            assertEquals(1, repository.countJobs(ProcessingJobStatus.FAILED, ProcessingJobType.MARK, examId));
            var failedJobs = repository.listJobs(
                    ProcessingJobStatus.FAILED, ProcessingJobType.MARK, examId, 10, 0);
            assertEquals(1, failedJobs.size());
            assertEquals("failed-model", failedJobs.getFirst().modelName());
            assertEquals("Plain failure reason", failedJobs.getFirst().failureReason());
            assertFalse(failedJobs.getFirst().retried());

            UUID retryId = UUID.randomUUID();
            assertEquals(retryId, repository.insertRetryJob(retryId, automaticMarkJob, userId));
            assertNull(repository.insertRetryJob(UUID.randomUUID(), automaticMarkJob, userId));
            ProcessingJobRepository.JobRecord retry = repository.retryOfJob(automaticMarkJob);
            assertEquals(retryId, retry.id());
            assertEquals(ProcessingJobStatus.QUEUED, retry.status());
            assertEquals(ProcessingJobType.MARK, retry.type());
            assertEquals(ProcessingMarkMode.RUBRIC, retry.markMode());
            assertEquals(paperId, retry.questionPaperId());
            assertEquals(userId, retry.queuedBy());
            var retainedFailure = repository.listJobs(
                    ProcessingJobStatus.FAILED, ProcessingJobType.MARK, examId, 10, 0).getFirst();
            assertTrue(retainedFailure.retried());

            var statusCounts = repository.statusCounts();
            assertTrue(statusCounts.queued() > 0);
            assertTrue(statusCounts.failed() > 0);
            var progress = repository.examProgress().stream()
                    .filter(exam -> exam.examId().equals(examId)).findFirst().orElseThrow();
            assertEquals(1, progress.identified());
            assertEquals(3, progress.read());
            assertEquals(1, progress.marked());
            assertEquals(1, progress.failed());

            jdbc.update("UPDATE exam_rubrics SET rubric_text = '' WHERE exam_id = ?", examId);
            UUID waitingSubmission = UUID.randomUUID();
            addBaseRecords(jdbc, userId, waitingSubmission, "controller");
            jdbc.update("UPDATE answer_submissions SET question_paper_id = ? WHERE id = ?", paperId, waitingSubmission);
            UUID secondStudentId = addStudent(jdbc, "R25AUTO002");
            jdbc.update("UPDATE answer_submissions SET student_id = ?, status = 'IDENTIFIED' WHERE id = ?",
                    secondStudentId, waitingSubmission);
            queueAndFinishReading(repository, jdbc, waitingSubmission, null);
            assertNull(repository.queueRubricMarkIfPresent(UUID.randomUUID(), waitingSubmission));
            var waitingRow = browseService.list(null, null, null, null, null, null, null, null, null)
                    .stream().filter(row -> row.submissionId().equals(waitingSubmission)).findFirst().orElseThrow();
            assertEquals(SubmissionProcessingStage.READ, waitingRow.processingStage());
            assertEquals(SubmissionProcessingState.WAITING_FOR_RUBRIC, waitingRow.processingState());
        } finally {
            admin.execute("DROP SCHEMA " + schema + " CASCADE");
        }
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

    private UUID addBaseRecords(JdbcTemplate jdbc, UUID userId, UUID submissionId, String username) {
        Integer userCount = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id = ?", Integer.class, userId);
        if (userCount == null || userCount == 0) {
            jdbc.update("""
                    INSERT INTO users (id, username, password_hash, enabled, display_name, role)
                    VALUES (?, ?, 'unused-test-hash', TRUE, 'Test Controller', 'EXAM_CONTROLLER')
                    """, userId, username);
        }
        UUID examId = UUID.randomUUID();
        Integer examCount = jdbc.queryForObject("SELECT COUNT(*) FROM exams WHERE created_by = ?", Integer.class, userId);
        if (examCount == null || examCount == 0) {
            jdbc.update("""
                    INSERT INTO exams (id, name, subject_name, branch, year, exam_date, created_by)
                    VALUES (?, 'Test exam', 'Test subject', 'CSE', 1, CURRENT_DATE, ?)
                    """, examId, userId);
        } else {
            examId = jdbc.queryForObject("SELECT id FROM exams WHERE created_by = ? LIMIT 1", UUID.class, userId);
        }
        jdbc.update("INSERT INTO answer_submissions (id, exam_id, scanner_user_id) VALUES (?, ?, ?)",
                submissionId, examId, userId);
        jdbc.update("INSERT INTO answer_pages (id, submission_id, stored_filename, content_type, page_number) VALUES (?, ?, ?, ?, 1)",
                UUID.randomUUID(), submissionId, UUID.randomUUID() + ".jpg", "image/jpeg");
        return examId;
    }

    private UUID addStudent(JdbcTemplate jdbc, String rollNumber) {
        UUID studentId = UUID.randomUUID();
        jdbc.update("INSERT INTO students (id, roll_number, branch, year_of_study) VALUES (?, ?, 'CSE', 1)",
                studentId, rollNumber);
        return studentId;
    }

    private UUID queueAndFinishReading(
            ProcessingJobRepository repository, JdbcTemplate jdbc, UUID submissionId, UUID queuedBy) {
        UUID jobId = UUID.randomUUID();
        assertEquals(jobId, repository.insertReadJob(jobId, submissionId, queuedBy));
        jdbc.update("UPDATE processing_jobs SET run_after = CURRENT_TIMESTAMP - INTERVAL '1 hour' WHERE id = ?", jobId);
        ProcessingJobRepository.ClaimedJob claimed = repository.claimNextJob();
        assertEquals(jobId, claimed.id());
        UUID runId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO transcription_runs (id, submission_id, processing_job_id, provider, model_name, succeeded)
                VALUES (?, ?, ?, 'openai', 'test-model', TRUE)
                """, runId, submissionId, jobId);
        repository.finish(jobId, claimed.attempts(), ProcessingJobStatus.RUNNING.succeed(), runId, null, null);
        return jobId;
    }
}
