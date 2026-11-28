ALTER TABLE exams
    ADD COLUMN semester SMALLINT,
    ADD COLUMN subject_mapping_id VARCHAR(120),
    ADD CONSTRAINT ck_exams_semester CHECK (semester IS NULL OR semester IN (1, 2));

ALTER TABLE answer_submissions
    ADD COLUMN question_paper_id UUID;

CREATE UNIQUE INDEX uq_question_papers_exam_and_id
    ON question_papers (exam_id, id);

ALTER TABLE answer_submissions
    ADD CONSTRAINT fk_answer_submissions_exam_paper
    FOREIGN KEY (exam_id, question_paper_id) REFERENCES question_papers (exam_id, id);

CREATE INDEX ix_answer_submissions_question_paper_id
    ON answer_submissions (question_paper_id);
