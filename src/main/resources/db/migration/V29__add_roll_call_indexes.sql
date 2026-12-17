CREATE INDEX ix_students_branch_year_roll
    ON students (LOWER(branch), year_of_study, roll_number);

CREATE INDEX ix_answer_submissions_exam_student_created
    ON answer_submissions (exam_id, student_id, created_at, id);
