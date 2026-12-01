ALTER TABLE processing_jobs
    ADD COLUMN retry_of_job_id UUID,
    ADD CONSTRAINT uq_processing_jobs_retry_identity UNIQUE (id, submission_id, job_type),
    ADD CONSTRAINT fk_processing_jobs_retry_source
        FOREIGN KEY (retry_of_job_id, submission_id, job_type)
        REFERENCES processing_jobs (id, submission_id, job_type),
    ADD CONSTRAINT ck_processing_jobs_not_self_retry
        CHECK (retry_of_job_id IS NULL OR retry_of_job_id <> id);

CREATE UNIQUE INDEX uq_processing_jobs_retry_of
    ON processing_jobs (retry_of_job_id)
    WHERE retry_of_job_id IS NOT NULL;

CREATE INDEX ix_processing_jobs_submission_created
    ON processing_jobs (submission_id, created_at DESC, id DESC);

CREATE INDEX ix_processing_jobs_created
    ON processing_jobs (created_at DESC, id DESC);
