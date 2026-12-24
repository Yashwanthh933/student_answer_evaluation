ALTER TABLE exams
    ADD COLUMN academic_year VARCHAR(9);

UPDATE exams
SET academic_year = TO_CHAR(exam_date, 'YYYY') || '-'
        || (EXTRACT(YEAR FROM exam_date)::INTEGER + 1)::TEXT;

ALTER TABLE exams
    ALTER COLUMN academic_year SET DEFAULT (
        EXTRACT(YEAR FROM CURRENT_DATE)::INTEGER::TEXT || '-'
        || (EXTRACT(YEAR FROM CURRENT_DATE)::INTEGER + 1)::TEXT
    ),
    ALTER COLUMN academic_year SET NOT NULL,
    ADD CONSTRAINT ck_exams_academic_year_consecutive
        CHECK (
            CASE
                WHEN academic_year ~ '^[0-9]{4}-[0-9]{4}$'
                    THEN SPLIT_PART(academic_year, '-', 2)::INTEGER
                        = SPLIT_PART(academic_year, '-', 1)::INTEGER + 1
                ELSE FALSE
            END
        ),
    ADD CONSTRAINT uq_exams_academic_year_subject
        UNIQUE (name, branch, regulation, year, semester, academic_year, subject_mapping_id);
