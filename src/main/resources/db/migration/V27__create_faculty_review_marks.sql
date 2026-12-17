ALTER TABLE marking_runs
    ADD CONSTRAINT uq_marking_runs_id_submission UNIQUE (id, submission_id);

ALTER TABLE review_assignments
    ADD COLUMN initial_marking_run_id UUID,
    ADD COLUMN opened_at TIMESTAMPTZ,
    ADD CONSTRAINT fk_review_assignments_initial_run_same_submission
        FOREIGN KEY (initial_marking_run_id, submission_id) REFERENCES marking_runs(id, submission_id);

CREATE TABLE review_marks (
    submission_id UUID NOT NULL REFERENCES answer_submissions(id) ON DELETE CASCADE,
    question_label VARCHAR(80) NOT NULL,
    current_marks NUMERIC NOT NULL CHECK (current_marks >= 0),
    maximum_marks NUMERIC NOT NULL CHECK (maximum_marks >= 0 AND current_marks <= maximum_marks),
    source VARCHAR(20) NOT NULL CHECK (source IN ('AI', 'FACULTY')),
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by UUID NOT NULL REFERENCES users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (submission_id, question_label)
);

CREATE TABLE mark_changes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id UUID NOT NULL,
    question_label VARCHAR(80) NOT NULL,
    old_marks NUMERIC NOT NULL CHECK (old_marks >= 0),
    new_marks NUMERIC NOT NULL CHECK (new_marks >= 0),
    maximum_marks NUMERIC NOT NULL CHECK (
        maximum_marks >= 0 AND old_marks <= maximum_marks AND new_marks <= maximum_marks
    ),
    reason VARCHAR(500) NOT NULL CHECK (reason ~ '[^[:space:]]'),
    changed_by UUID NOT NULL REFERENCES users(id),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (submission_id, question_label)
        REFERENCES review_marks(submission_id, question_label) ON DELETE CASCADE
);

CREATE INDEX ix_mark_changes_submission_question
    ON mark_changes (submission_id, question_label, changed_at DESC);
