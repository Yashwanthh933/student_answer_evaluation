ALTER TABLE processing_jobs
    ADD COLUMN model_provider VARCHAR(80),
    ADD COLUMN model_name VARCHAR(160),
    ADD COLUMN model_endpoint TEXT,
    ADD COLUMN model_api_key_env VARCHAR(120),
    ADD COLUMN model_can_read_images BOOLEAN,
    ADD CONSTRAINT ck_processing_job_model_snapshot CHECK (
        (model_provider IS NULL AND model_name IS NULL AND model_endpoint IS NULL
            AND model_api_key_env IS NULL AND model_can_read_images IS NULL)
        OR (model_provider IS NOT NULL AND model_name IS NOT NULL AND model_endpoint IS NOT NULL
            AND model_api_key_env IS NOT NULL AND model_can_read_images IS NOT NULL)
    );
