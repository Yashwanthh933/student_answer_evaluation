ALTER TABLE answer_submissions
    ADD COLUMN student_id UUID REFERENCES students(id),
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'SCANNED',
    ADD COLUMN identity_confirmed_by UUID REFERENCES users(id),
    ADD COLUMN identity_confirmed_at TIMESTAMPTZ,
    ADD COLUMN branch_year_mismatch BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN duplicate_for_exam BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX ix_answer_submissions_student_id ON answer_submissions (student_id);
