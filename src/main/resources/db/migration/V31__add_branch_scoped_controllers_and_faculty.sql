ALTER TABLE users
    ADD COLUMN branch_scope VARCHAR(80);

ALTER TABLE users
    DROP CONSTRAINT ck_users_role,
    ADD CONSTRAINT ck_users_role CHECK (role IN (
        'SUPER_ADMIN', 'EXAM_CONTROLLER', 'BRANCH_EXAM_CONTROLLER', 'SCANNER', 'FACULTY'
    )),
    ADD CONSTRAINT ck_users_branch_scope CHECK (
        (role = 'BRANCH_EXAM_CONTROLLER' AND branch_scope IS NOT NULL AND BTRIM(branch_scope) <> '')
        OR (role <> 'BRANCH_EXAM_CONTROLLER' AND branch_scope IS NULL)
    );

ALTER TABLE student_imports ADD COLUMN branch_scope VARCHAR(80);
CREATE INDEX ix_student_imports_branch_scope ON student_imports (branch_scope, uploaded_at DESC);

ALTER TABLE user_management_audit
    DROP CONSTRAINT user_management_audit_action_check,
    ADD CONSTRAINT user_management_audit_action_check CHECK (action IN (
        'USER_CREATED', 'USER_DISABLED', 'USER_ENABLED', 'PASSWORD_RESET', 'PASSWORD_CHANGED',
        'FACULTY_ACCOUNT_IMPORTED', 'FACULTY_PROFILE_UPDATED'
    ));

CREATE TABLE faculty_profiles (
    user_id UUID PRIMARY KEY REFERENCES users(id),
    primary_department VARCHAR(80) NOT NULL CHECK (BTRIM(primary_department) <> ''),
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE faculty_branches (
    faculty_user_id UUID NOT NULL REFERENCES faculty_profiles(user_id),
    branch VARCHAR(80) NOT NULL CHECK (BTRIM(branch) <> ''),
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (faculty_user_id, branch)
);

CREATE INDEX ix_faculty_branches_branch ON faculty_branches (branch, faculty_user_id);
