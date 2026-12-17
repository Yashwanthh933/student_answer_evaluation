ALTER TABLE users
    DROP CONSTRAINT ck_users_role,
    ADD CONSTRAINT ck_users_role CHECK (role IN (
        'SUPER_ADMIN', 'EXAM_CONTROLLER', 'SCANNER', 'FACULTY'
    ));

CREATE TABLE review_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id UUID NOT NULL REFERENCES answer_submissions(id) ON DELETE CASCADE,
    faculty_user_id UUID NOT NULL REFERENCES users(id),
    assigned_by UUID NOT NULL REFERENCES users(id),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE UNIQUE INDEX uq_review_assignments_active_submission
    ON review_assignments (submission_id) WHERE active = TRUE;

CREATE INDEX ix_review_assignments_submission_history
    ON review_assignments (submission_id, assigned_at DESC);

CREATE INDEX ix_review_assignments_faculty_active
    ON review_assignments (faculty_user_id, assigned_at DESC) WHERE active = TRUE;
