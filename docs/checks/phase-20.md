## Check

No additional software is needed. Start PostgreSQL and run the app using the **Run** setup above. Flyway creates the exam-paper and exam-rubric links and attaches existing papers and submissions to the closed `Unassigned (before Module 5)` placeholder exam. Existing stored PDF files are kept in place.

1. Sign in as `paper_uploader` (Exam Controller), open **Question papers**, select an exam, and upload a PDF. Upload another PDF for that same exam. The page should show the second as current and the first in the replaced-file history.
2. Check the database rows and verify both server-named files remain in `storage/`:

   ```sh
   psql -h localhost -U answer_app -d answer_scripts -c "SELECT e.name, p.display_filename, p.stored_filename, p.replaced FROM question_papers p JOIN exams e ON e.id = p.exam_id ORDER BY e.name, p.uploaded_at DESC;"
   ```

3. Open **Rubrics**, select that exam, enter a rubric, save, and reload. The rubric should remain attached to the exam. Only Exam Controllers can open this page; Super Admins and scanners are refused.
4. For an exam-linked marking check, submit a script after choosing that exam in the scanner page. In **Read and mark scripts**, open that submission. It should show the exam's current paper and rubric without a paper dropdown. Select **Mark with rubric** to check the saved rubric is used; this needs a selected image-capable model and its provider API key configured.
5. Open a submission assigned to `Unassigned (before Module 5)`. Its marking section should still offer the question-paper dropdown. The dropdown includes replaced papers for legacy submissions.

## Boundaries

Built: question papers are attached to exams with one current row and retained replaced rows; rubrics are stored per exam; legacy papers and submissions use the closed placeholder exam; marking selects the submission exam's current paper and rubric automatically.

Not built in Phase 20: scanner exam selection, choosing an exam while submitting new pages, student lists, automatic reading or marking, or later Module 5 phases.
