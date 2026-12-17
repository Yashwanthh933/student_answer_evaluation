CREATE TABLE final_marks (
    submission_id UUID NOT NULL,
    question_label VARCHAR(80) NOT NULL,
    marks NUMERIC NOT NULL CHECK (marks >= 0),
    maximum_marks NUMERIC NOT NULL CHECK (maximum_marks >= 0 AND marks <= maximum_marks),
    counted BOOLEAN NOT NULL,
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by UUID NOT NULL REFERENCES users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (submission_id, question_label),
    FOREIGN KEY (submission_id, question_label)
        REFERENCES review_marks(submission_id, question_label) ON DELETE CASCADE
);

CREATE TABLE final_totals (
    submission_id UUID PRIMARY KEY REFERENCES answer_submissions(id) ON DELETE CASCADE,
    total_marks NUMERIC NOT NULL CHECK (total_marks >= 0),
    maximum_total NUMERIC NOT NULL CHECK (maximum_total >= 0 AND total_marks <= maximum_total),
    rubric_text TEXT NOT NULL,
    approved_by UUID NOT NULL REFERENCES users(id),
    approved_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by UUID NOT NULL REFERENCES users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
