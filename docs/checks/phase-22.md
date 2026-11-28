## Check

No additional software or API key is needed. Start PostgreSQL and run the app using the **Run** setup above. Sign in as `super_admin`, `paper_uploader` (Exam Controller), or `scanner`.

1. Create two exams with different branches, subjects, or years, then submit several scripts to them as a scanner. Open **Browse**. It should group exams by branch and year, and show a submission count at each branch, year, and exam. The counts should match the submissions list.
2. Select a branch, then a year, then an exam from **Browse**. Each link should open **Submissions** with that filter selected. In the list, apply Exam, Subject, Branch, and Year individually, then combine two or more filters; the displayed rows should satisfy every selected filter.
3. Each row should show the submission UUID as its number, exam, subject, branch, year, scanner display name, page count, and submission time. As a scanner, sign in with a different account and confirm only that scanner's own submissions and page images appear.
4. Sign in as `paper_uploader` (Exam Controller). The list should show submissions from all scanners, and confirm the **Read and mark scripts** link is available. The Examination Controller can read pages and mark with or without a rubric; model settings remain Super Admin-only.
5. The list and Browse counts come from database queries. To compare recent rows and page counts with the database:

   ```sh
   psql -h localhost -U answer_app -d answer_scripts -c "SELECT s.id AS submission_number, e.name AS exam, e.subject_name, e.branch, e.year, u.display_name AS scanner, COUNT(p.id) AS page_count, s.created_at AS submitted_at FROM answer_submissions s JOIN exams e ON e.id = s.exam_id JOIN users u ON u.id = s.scanner_user_id LEFT JOIN answer_pages p ON p.submission_id = s.id GROUP BY s.id, e.id, u.id ORDER BY s.created_at DESC, s.id DESC LIMIT 20;"
   ```

## Boundaries

Built: shared role-scoped submission filters, database-backed submission rows and branch/year/exam counts, and Browse links that open the corresponding filtered list. Scanner page previews remain available only for the scanner's own submissions.

Not built in Phase 22: section or roll-number filters, student identity, automatic reading or marking, or the Phase 23 access review.
