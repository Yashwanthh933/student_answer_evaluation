## Check

No additional software or API key is needed. Start PostgreSQL and run the app using the **Run** setup above. Flyway creates the `exams` table on startup. Sign in as `paper_uploader` (Exam Controller), then open **Manage exams** from the role page.

1. Create two exams with exam name `Mid Term 1`, subject `DBMS`, year `2`, and different branches: one `CSE` and one `AIML`. The list should show both records.
2. Edit one exam's name, subject, course code, date or status. Choose `CLOSED` to close it (or `OPEN` to reopen it), select **Save changes**, and reload the page. The saved values should remain.
3. Sign in as `scanner` and open `http://localhost:8080/exams.html` directly. Access should be denied.

The branch/year dropdowns are loaded from `config/reference-data.json` on page load. Edit that file and reload **Manage exams** to see the new options. `EXAM_REFERENCE_DATA_FILE` can point to a different JSON file; if it is unset, the app uses `./config/reference-data.json`.

## Boundaries

Built: database-backed exams with create/list/edit/open/close operations, reference-data-driven branch and year dropdowns, and access restricted to Exam Controllers.

Not built in Phase 19: attaching question papers or rubrics to exams, scanner exam selection, moving existing data to exams, exam deletion, student lists, automatic reading or marking, or later Module 5 phases.
