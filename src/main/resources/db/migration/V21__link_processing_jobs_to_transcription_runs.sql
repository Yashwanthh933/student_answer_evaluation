ALTER TABLE transcription_runs
    ADD COLUMN processing_job_id UUID REFERENCES processing_jobs(id) ON DELETE SET NULL;

CREATE UNIQUE INDEX uq_transcription_runs_processing_job
    ON transcription_runs (processing_job_id)
    WHERE processing_job_id IS NOT NULL;

ALTER TABLE processing_jobs
    ADD CONSTRAINT processing_jobs_result_run_fkey
    FOREIGN KEY (result_run_id) REFERENCES transcription_runs(id);
