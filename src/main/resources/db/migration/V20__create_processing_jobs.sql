CREATE TABLE processing_jobs (
    id UUID PRIMARY KEY,
    submission_id UUID NOT NULL REFERENCES answer_submissions(id) ON DELETE CASCADE,
    job_type VARCHAR(16) NOT NULL CHECK (job_type IN ('READ', 'MARK')),
    mark_mode VARCHAR(16) CHECK (mark_mode IN ('NO_RUBRIC', 'RUBRIC')),
    status VARCHAR(16) NOT NULL CHECK (status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    run_after TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMPTZ,
    finished_at TIMESTAMPTZ,
    failure_reason TEXT,
    result_run_id UUID,
    queued_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_processing_job_mode CHECK (
        (job_type = 'READ' AND mark_mode IS NULL)
        OR (job_type = 'MARK' AND mark_mode IS NOT NULL)
    )
);

CREATE INDEX ix_processing_jobs_due
    ON processing_jobs (run_after, created_at)
    WHERE status = 'QUEUED';

CREATE UNIQUE INDEX uq_processing_jobs_active_submission_type
    ON processing_jobs (submission_id, job_type)
    WHERE status IN ('QUEUED', 'RUNNING');
