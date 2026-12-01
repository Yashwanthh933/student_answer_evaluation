package com.answerscripts.processing;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProcessingJobRepository {

    private final JdbcTemplate jdbcTemplate;

    public ProcessingJobRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UUID enabledUserId(String username) {
        List<UUID> ids = jdbcTemplate.query(
                "SELECT id FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), username);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    public Integer pageCount(UUID submissionId) {
        List<Integer> counts = jdbcTemplate.query("""
                SELECT COUNT(page.id) AS page_count
                FROM answer_submissions submission
                LEFT JOIN answer_pages page ON page.submission_id = submission.id
                WHERE submission.id = ?
                GROUP BY submission.id
                """, (rs, row) -> rs.getInt("page_count"), submissionId);
        return counts.isEmpty() ? null : counts.getFirst();
    }

    public boolean submissionExists(UUID submissionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM answer_submissions WHERE id = ?", Integer.class, submissionId);
        return count != null && count > 0;
    }

    public boolean hasSuccessfulReading(UUID submissionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM transcription_runs WHERE submission_id = ? AND succeeded = TRUE",
                Integer.class, submissionId);
        return count != null && count > 0;
    }

    public UUID insertReadJob(UUID id, UUID submissionId, UUID queuedBy) {
        return insertJob(id, submissionId, ProcessingJobType.READ, null, null, queuedBy,
                ProcessingJobStatus.QUEUED, null);
    }

    public UUID insertMarkJob(
            UUID id, UUID submissionId, ProcessingMarkMode mode, UUID questionPaperId, UUID queuedBy,
            ProcessingJobStatus initialStatus, String failureReason) {
        return insertJob(id, submissionId, ProcessingJobType.MARK, mode, questionPaperId, queuedBy,
                initialStatus, failureReason);
    }

    public UUID queueRubricMarkIfPresent(UUID id, UUID submissionId) {
        List<UUID> ids = jdbcTemplate.query("""
                INSERT INTO processing_jobs (id, submission_id, job_type, mark_mode, question_paper_id, status)
                SELECT ?, submission.id, 'MARK', 'RUBRIC', submission.question_paper_id, 'QUEUED'
                FROM answer_submissions submission
                JOIN exam_rubrics rubric ON rubric.exam_id = submission.exam_id
                WHERE submission.id = ? AND BTRIM(rubric.rubric_text) <> ''
                ON CONFLICT (submission_id, job_type) WHERE status IN ('QUEUED', 'RUNNING')
                DO NOTHING
                RETURNING id
                """, (rs, row) -> rs.getObject("id", UUID.class), id, submissionId);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    private UUID insertJob(
            UUID id, UUID submissionId, ProcessingJobType type, ProcessingMarkMode mode,
            UUID questionPaperId, UUID queuedBy, ProcessingJobStatus status, String failureReason) {
        List<UUID> ids = jdbcTemplate.query(
                "INSERT INTO processing_jobs (id, submission_id, job_type, mark_mode, question_paper_id, "
                        + "status, failure_reason, finished_at, queued_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, CASE WHEN ? = 'FAILED' THEN CURRENT_TIMESTAMP END, ?) "
                        + "ON CONFLICT (submission_id, job_type) WHERE status IN ('QUEUED', 'RUNNING') "
                        + "DO NOTHING RETURNING id",
                (rs, row) -> rs.getObject("id", UUID.class), id, submissionId, type.name(),
                mode == null ? null : mode.name(), questionPaperId, status.name(), failureReason,
                status.name(), queuedBy);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    public JobRecord activeJob(UUID submissionId, ProcessingJobType type) {
        List<JobRecord> jobs = jdbcTemplate.query(
                "SELECT id, submission_id, job_type, mark_mode, status, attempts, run_after, started_at, "
                        + "finished_at, failure_reason, result_run_id, marking_result_run_id, question_paper_id, "
                        + "queued_by, created_at "
                        + "FROM processing_jobs WHERE submission_id = ? AND job_type = ? AND status IN (?, ?) "
                        + "ORDER BY created_at DESC LIMIT 1",
                (rs, row) -> mapJob(rs), submissionId, type.name(),
                ProcessingJobStatus.QUEUED.name(), ProcessingJobStatus.RUNNING.name());
        return jobs.isEmpty() ? null : jobs.getFirst();
    }

    public JobRecord job(UUID id) {
        List<JobRecord> jobs = jdbcTemplate.query(
                "SELECT id, submission_id, job_type, mark_mode, status, attempts, run_after, started_at, "
                        + "finished_at, failure_reason, result_run_id, marking_result_run_id, question_paper_id, "
                        + "queued_by, created_at "
                        + "FROM processing_jobs WHERE id = ?",
                (rs, row) -> mapJob(rs), id);
        return jobs.isEmpty() ? null : jobs.getFirst();
    }

    public JobRecord retryOfJob(UUID originalJobId) {
        List<JobRecord> jobs = jdbcTemplate.query(
                "SELECT id, submission_id, job_type, mark_mode, status, attempts, run_after, started_at, "
                        + "finished_at, failure_reason, result_run_id, marking_result_run_id, question_paper_id, "
                        + "queued_by, created_at FROM processing_jobs WHERE retry_of_job_id = ?",
                (rs, row) -> mapJob(rs), originalJobId);
        return jobs.isEmpty() ? null : jobs.getFirst();
    }

    public UUID insertRetryJob(UUID id, UUID originalJobId, UUID queuedBy) {
        List<UUID> ids = jdbcTemplate.query("""
                INSERT INTO processing_jobs (id, submission_id, job_type, mark_mode,
                    question_paper_id, status, queued_by, retry_of_job_id)
                SELECT ?, original.submission_id, original.job_type, original.mark_mode,
                    original.question_paper_id, 'QUEUED', ?, original.id
                FROM processing_jobs original
                WHERE original.id = ? AND original.status = 'FAILED'
                ON CONFLICT DO NOTHING
                RETURNING id
                """, (rs, row) -> rs.getObject("id", UUID.class), id, queuedBy, originalJobId);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    public ProcessingStatusCounts statusCounts() {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FILTER (WHERE status = 'QUEUED') AS queued,
                       COUNT(*) FILTER (WHERE status = 'RUNNING') AS running,
                       COUNT(*) FILTER (WHERE status = 'SUCCEEDED') AS succeeded,
                       COUNT(*) FILTER (WHERE status = 'FAILED') AS failed
                FROM processing_jobs
                """, (rs, row) -> new ProcessingStatusCounts(
                rs.getLong("queued"), rs.getLong("running"),
                rs.getLong("succeeded"), rs.getLong("failed")));
    }

    public List<ExamProgress> examProgress() {
        return jdbcTemplate.query("""
                SELECT exam.id, exam.name, exam.subject_name, exam.branch, exam.year,
                       COUNT(submission.id) FILTER (WHERE submission.student_id IS NOT NULL) AS identified,
                       COUNT(submission.id) FILTER (WHERE EXISTS (
                           SELECT 1 FROM transcription_runs run
                           WHERE run.submission_id = submission.id AND run.succeeded = TRUE
                       )) AS read,
                       COUNT(submission.id) FILTER (WHERE EXISTS (
                           SELECT 1 FROM marking_runs run
                           WHERE run.submission_id = submission.id AND run.succeeded = TRUE
                       )) AS marked,
                       COUNT(submission.id) FILTER (WHERE latest_job.status = 'FAILED') AS failed
                FROM exams exam
                LEFT JOIN answer_submissions submission ON submission.exam_id = exam.id
                LEFT JOIN LATERAL (
                    SELECT job.status
                    FROM processing_jobs job
                    WHERE job.submission_id = submission.id
                    ORDER BY job.created_at DESC, job.id DESC
                    LIMIT 1
                ) latest_job ON TRUE
                GROUP BY exam.id
                ORDER BY exam.exam_date DESC, exam.name, exam.branch, exam.year, exam.id
                """, (rs, row) -> new ExamProgress(rs.getObject("id", UUID.class),
                rs.getString("name"), rs.getString("subject_name"), rs.getString("branch"),
                rs.getInt("year"), rs.getLong("identified"), rs.getLong("read"),
                rs.getLong("marked"), rs.getLong("failed")));
    }

    public long countJobs(ProcessingJobStatus status, ProcessingJobType type, UUID examId) {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(*)
                FROM processing_jobs job
                JOIN answer_submissions submission ON submission.id = job.submission_id
                WHERE 1 = 1
                """);
        List<Object> parameters = new ArrayList<>();
        appendJobFilters(sql, parameters, status, type, examId);
        Long count = jdbcTemplate.queryForObject(sql.toString(), Long.class, parameters.toArray());
        return count == null ? 0 : count;
    }

    public List<ProcessingListItem> listJobs(
            ProcessingJobStatus status, ProcessingJobType type, UUID examId, int pageSize, long offset) {
        StringBuilder sql = new StringBuilder("""
                SELECT job.id, job.submission_id, submission.exam_id, exam.name AS exam_name,
                       exam.subject_name, exam.branch, exam.year, job.job_type, job.mark_mode, job.status,
                       job.attempts, job.model_provider, job.model_name, job.failure_reason,
                       job.created_at, job.started_at, job.finished_at, job.run_after,
                       EXISTS (SELECT 1 FROM processing_jobs retry WHERE retry.retry_of_job_id = job.id) AS retried
                FROM processing_jobs job
                JOIN answer_submissions submission ON submission.id = job.submission_id
                JOIN exams exam ON exam.id = submission.exam_id
                WHERE 1 = 1
                """);
        List<Object> parameters = new ArrayList<>();
        appendJobFilters(sql, parameters, status, type, examId);
        sql.append(" ORDER BY job.created_at DESC, job.id DESC LIMIT ? OFFSET ?");
        parameters.add(pageSize);
        parameters.add(offset);
        return jdbcTemplate.query(sql.toString(), (rs, row) -> {
            String mode = rs.getString("mark_mode");
            return new ProcessingListItem(rs.getObject("id", UUID.class),
                    rs.getObject("submission_id", UUID.class), rs.getObject("exam_id", UUID.class),
                    rs.getString("exam_name"), rs.getString("subject_name"), rs.getString("branch"),
                    rs.getInt("year"), ProcessingJobType.valueOf(rs.getString("job_type")),
                    mode == null ? null : ProcessingMarkMode.valueOf(mode),
                    ProcessingJobStatus.valueOf(rs.getString("status")), rs.getInt("attempts"),
                    rs.getString("model_provider"), rs.getString("model_name"),
                    rs.getString("failure_reason"), instant(rs.getTimestamp("created_at")),
                    instant(rs.getTimestamp("started_at")), instant(rs.getTimestamp("finished_at")),
                    instant(rs.getTimestamp("run_after")), rs.getBoolean("retried"));
        }, parameters.toArray());
    }

    private void appendJobFilters(
            StringBuilder sql, List<Object> parameters,
            ProcessingJobStatus status, ProcessingJobType type, UUID examId) {
        if (status != null) {
            sql.append(" AND job.status = ?");
            parameters.add(status.name());
        }
        if (type != null) {
            sql.append(" AND job.job_type = ?");
            parameters.add(type.name());
        }
        if (examId != null) {
            sql.append(" AND submission.exam_id = ?");
            parameters.add(examId);
        }
    }

    public JobModel modelForJob(UUID jobId) {
        List<JobModel> models = jdbcTemplate.query("""
                SELECT model_provider, model_name, model_endpoint, model_api_key_env, model_can_read_images
                FROM processing_jobs WHERE id = ? AND model_provider IS NOT NULL
                """, (rs, row) -> new JobModel(rs.getString("model_provider"), rs.getString("model_name"),
                rs.getString("model_endpoint"), rs.getString("model_api_key_env"),
                rs.getBoolean("model_can_read_images")), jobId);
        return models.isEmpty() ? null : models.getFirst();
    }

    public UUID readingRunForJob(UUID jobId) {
        List<UUID> runIds = jdbcTemplate.query(
                "SELECT id FROM transcription_runs WHERE processing_job_id = ?",
                (rs, row) -> rs.getObject("id", UUID.class), jobId);
        return runIds.isEmpty() ? null : runIds.getFirst();
    }

    public UUID markingRunForJob(UUID jobId) {
        List<UUID> runIds = jdbcTemplate.query(
                "SELECT id FROM marking_runs WHERE processing_job_id = ?",
                (rs, row) -> rs.getObject("id", UUID.class), jobId);
        return runIds.isEmpty() ? null : runIds.getFirst();
    }

    public void saveModelSnapshot(
            UUID jobId, String provider, String modelName, String endpoint, String apiKeyEnv, boolean canReadImages) {
        jdbcTemplate.update("""
                UPDATE processing_jobs
                SET model_provider = ?, model_name = ?, model_endpoint = ?,
                    model_api_key_env = ?, model_can_read_images = ?
                WHERE id = ? AND status = ? AND model_provider IS NULL
                """, provider, modelName, endpoint, apiKeyEnv, canReadImages,
                jobId, ProcessingJobStatus.RUNNING.name());
    }

    public ClaimedJob claimNextJob() {
        List<ClaimedJob> jobs = jdbcTemplate.query("""
                UPDATE processing_jobs AS job
                SET status = ?, attempts = attempts + 1,
                    started_at = CURRENT_TIMESTAMP, finished_at = NULL, failure_reason = NULL
                WHERE job.id = (
                    SELECT id FROM processing_jobs
                    WHERE status = ? AND run_after <= CURRENT_TIMESTAMP
                    ORDER BY run_after, created_at, id
                    FOR UPDATE SKIP LOCKED
                    LIMIT 1
                )
                RETURNING job.id, job.submission_id, job.job_type, job.mark_mode,
                    job.question_paper_id, job.attempts
                """, (rs, row) -> {
                    String mode = rs.getString("mark_mode");
                    return new ClaimedJob(rs.getObject("id", UUID.class),
                            rs.getObject("submission_id", UUID.class),
                            ProcessingJobType.valueOf(rs.getString("job_type")),
                            mode == null ? null : ProcessingMarkMode.valueOf(mode),
                            rs.getObject("question_paper_id", UUID.class), rs.getInt("attempts"));
                }, ProcessingJobStatus.QUEUED.claim().name(), ProcessingJobStatus.QUEUED.name());
        return jobs.isEmpty() ? null : jobs.getFirst();
    }

    public void finish(
            UUID jobId, int attempt, ProcessingJobStatus status, UUID resultRunId,
            UUID markingResultRunId, String failureReason) {
        jdbcTemplate.update("""
                UPDATE processing_jobs
                SET status = ?, result_run_id = ?, marking_result_run_id = ?,
                    failure_reason = ?, finished_at = CURRENT_TIMESTAMP
                WHERE id = ? AND status = ? AND attempts = ?
                """, status.name(), resultRunId, markingResultRunId, failureReason, jobId,
                ProcessingJobStatus.RUNNING.name(), attempt);
    }

    public void retry(UUID jobId, int attempt, long delaySeconds) {
        jdbcTemplate.update("""
                UPDATE processing_jobs
                SET status = ?, run_after = CURRENT_TIMESTAMP + (? * INTERVAL '1 second'),
                    failure_reason = NULL, finished_at = NULL
                WHERE id = ? AND status = ? AND attempts = ?
                """, ProcessingJobStatus.QUEUED.name(), delaySeconds, jobId,
                ProcessingJobStatus.RUNNING.name(), attempt);
    }

    public int recoverStuckJobs(long stuckSeconds, int maximumAttempts) {
        List<StuckJob> stuck = jdbcTemplate.query("""
                SELECT id, attempts FROM processing_jobs
                WHERE status = ? AND started_at < CURRENT_TIMESTAMP - (? * INTERVAL '1 second')
                ORDER BY started_at FOR UPDATE SKIP LOCKED
                """, (rs, row) -> new StuckJob(rs.getObject("id", UUID.class), rs.getInt("attempts")),
                ProcessingJobStatus.RUNNING.name(), stuckSeconds);
        for (StuckJob job : stuck) {
            ProcessingJobStatus next = ProcessingJobStatus.RUNNING.afterFailure(true, job.attempts(), maximumAttempts);
            boolean exhausted = next == ProcessingJobStatus.FAILED;
            jdbcTemplate.update("""
                    UPDATE processing_jobs
                    SET status = ?, run_after = CURRENT_TIMESTAMP,
                        finished_at = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE NULL END,
                        failure_reason = CASE WHEN ?
                            THEN 'The job stopped before it could finish after 3 attempts.' ELSE NULL END
                    WHERE id = ? AND status = ?
                    """, next.name(), exhausted, exhausted, job.id(), ProcessingJobStatus.RUNNING.name());
        }
        return stuck.size();
    }

    private JobRecord mapJob(ResultSet rs) throws SQLException {
        String markMode = rs.getString("mark_mode");
        return new JobRecord(rs.getObject("id", UUID.class), rs.getObject("submission_id", UUID.class),
                ProcessingJobType.valueOf(rs.getString("job_type")),
                markMode == null ? null : ProcessingMarkMode.valueOf(markMode),
                ProcessingJobStatus.valueOf(rs.getString("status")), rs.getInt("attempts"),
                instant(rs.getTimestamp("run_after")), instant(rs.getTimestamp("started_at")),
                instant(rs.getTimestamp("finished_at")), rs.getString("failure_reason"),
                rs.getObject("result_run_id", UUID.class), rs.getObject("marking_result_run_id", UUID.class),
                rs.getObject("question_paper_id", UUID.class), rs.getObject("queued_by", UUID.class),
                instant(rs.getTimestamp("created_at")));
    }

    private String instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    public record JobRecord(UUID id, UUID submissionId, ProcessingJobType type, ProcessingMarkMode markMode,
            ProcessingJobStatus status, int attempts, String runAfter, String startedAt, String finishedAt,
            String failureReason, UUID resultRunId, UUID markingResultRunId, UUID questionPaperId,
            UUID queuedBy, String createdAt) {}

    public record ClaimedJob(UUID id, UUID submissionId, ProcessingJobType type, ProcessingMarkMode markMode,
            UUID questionPaperId, int attempts) {}
    public record JobModel(String provider, String modelName, String endpoint, String apiKeyEnv, boolean canReadImages) {}
    public record ProcessingStatusCounts(long queued, long running, long succeeded, long failed) {}
    public record ExamProgress(
            UUID examId, String examName, String subjectName, String branch, int year,
            long identified, long read, long marked, long failed) {}
    public record ProcessingListItem(
            UUID jobId, UUID submissionId, UUID examId, String examName, String subjectName,
            String branch, int year, ProcessingJobType type, ProcessingMarkMode markMode,
            ProcessingJobStatus status, int attempts, String modelProvider, String modelName,
            String failureReason, String createdAt, String startedAt, String finishedAt,
            String runAfter, boolean retried) {}
    private record StuckJob(UUID id, int attempts) {}
}
