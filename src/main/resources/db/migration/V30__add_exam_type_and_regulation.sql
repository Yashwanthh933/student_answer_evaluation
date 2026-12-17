ALTER TABLE exams
    ADD COLUMN exam_type VARCHAR(20) NOT NULL DEFAULT 'LEGACY'
        CHECK (exam_type IN ('MID_TERM_1', 'MID_TERM_2', 'END_SEMESTER', 'LEGACY')),
    ADD COLUMN regulation VARCHAR(3) NOT NULL DEFAULT 'R25'
        CHECK (regulation IN ('R23', 'R25'));

UPDATE exams
SET exam_type = CASE name
    WHEN 'Mid Term 1' THEN 'MID_TERM_1'
    WHEN 'Mid Term 2' THEN 'MID_TERM_2'
    WHEN 'End Semester' THEN 'END_SEMESTER'
    ELSE 'LEGACY'
END;
