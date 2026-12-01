ALTER TABLE processing_jobs
    ADD COLUMN question_paper_id UUID REFERENCES question_papers(id),
    ADD COLUMN marking_result_run_id UUID REFERENCES marking_runs(id) ON DELETE SET NULL,
    ADD CONSTRAINT ck_processing_job_result_type CHECK (
        (job_type = 'READ' AND marking_result_run_id IS NULL)
        OR (job_type = 'MARK' AND result_run_id IS NULL)
    );

ALTER TABLE marking_runs
    ADD COLUMN processing_job_id UUID REFERENCES processing_jobs(id) ON DELETE SET NULL;

CREATE UNIQUE INDEX uq_marking_runs_processing_job
    ON marking_runs (processing_job_id)
    WHERE processing_job_id IS NOT NULL;
