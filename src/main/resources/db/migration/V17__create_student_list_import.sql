CREATE TABLE students (
    id UUID PRIMARY KEY,
    roll_number VARCHAR(120) NOT NULL UNIQUE,
    name VARCHAR(200),
    branch VARCHAR(80) NOT NULL,
    year_of_study SMALLINT,
    section VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_students_year CHECK (year_of_study IS NULL OR year_of_study BETWEEN 1 AND 4)
);

CREATE TABLE student_imports (
    id UUID PRIMARY KEY,
    uploaded_by UUID NOT NULL REFERENCES users(id),
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    source_filename VARCHAR(255) NOT NULL,
    added_count INTEGER NOT NULL CHECK (added_count >= 0),
    updated_count INTEGER NOT NULL CHECK (updated_count >= 0),
    unchanged_count INTEGER NOT NULL CHECK (unchanged_count >= 0),
    rejected_count INTEGER NOT NULL CHECK (rejected_count >= 0),
    result_json JSONB NOT NULL
);

CREATE INDEX ix_student_imports_uploaded_at ON student_imports (uploaded_at DESC);
