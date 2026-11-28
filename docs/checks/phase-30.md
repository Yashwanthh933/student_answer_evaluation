# Phase 30: Correct a student link

## Run

Start PostgreSQL and the application using the [README run instructions](../../README.md#run). Create an identified submission as a Scanner, then sign in as the Exam Controller and open **Submissions**.

## Check

1. Expand **Correct student link** on a submission, check a different valid roll number, and save the change. The student shown on the row and any section, roll-prefix, or identity filters update to the new student.
2. Reopen the link editor. Its history shows the old student, new student, Exam Controller username, and change time. Make another correction and confirm the history shows both changes, newest first.
3. Try a roll number with one wrong character. A close same-branch suggestion is offered, as in Phase 27. Also confirm the branch/year and duplicate warnings require separate “Confirm anyway” acknowledgements.
4. Log in as a Scanner and then as Super Admin. Neither role can change a link; a direct POST to the correction endpoint is refused. Scanners can view link details only for their own submissions.

## Boundaries

- Corrections are available only for submissions that already have a student link.
- The server repeats the roll-number lookup and warning checks when saving. The Exam Controller's changes are recorded with old and new student IDs, actor, and time.
- No submission or student is deleted. This phase does not add student filters beyond Phase 29, AI suggestions, or automatic processing.
