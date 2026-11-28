CREATE TABLE student_link_changes (
    id UUID PRIMARY KEY,
    submission_id UUID NOT NULL REFERENCES answer_submissions(id) ON DELETE CASCADE,
    old_student_id UUID NOT NULL REFERENCES students(id),
    new_student_id UUID NOT NULL REFERENCES students(id),
    changed_by UUID NOT NULL REFERENCES users(id),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_student_link_changes_submission_changed_at
    ON student_link_changes (submission_id, changed_at DESC);
