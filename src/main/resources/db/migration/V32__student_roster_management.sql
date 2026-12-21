ALTER TABLE students
    ADD COLUMN regulation VARCHAR(3),
    ADD COLUMN created_by UUID REFERENCES users(id),
    ADD CONSTRAINT ck_students_regulation CHECK (regulation IS NULL OR regulation ~ '^R[0-9]{2}$');

-- Keep the change history even when an unreferenced student is removed.
CREATE TABLE student_record_changes (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL,
    changed_by UUID NOT NULL REFERENCES users(id),
    operation VARCHAR(10) NOT NULL CHECK (operation IN ('UPDATE', 'DELETE')),
    old_values JSONB NOT NULL,
    new_values JSONB,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX ix_student_record_changes_student ON student_record_changes (student_id, changed_at DESC);
