# Phase 40: The review screen and mark changes

## Run

Set up PostgreSQL and the app environment as described in [README](../../README.md). Run the checks:

~~~sh
mvn test
~~~

Start the app with `mvn spring-boot:run`. Use an Exam Controller account to assign a successfully marked script to a Faculty account. The script must have a successful AI marking result and saved transcription.

## Check

1. Sign in as the assigned Faculty member, open **My reviews**, and select the submission number. In the review detail, submit a mark change with an empty reason; the server must refuse it. The interface also requires a reason before submitting.
2. Enter a mark within its maximum and a short reason. The running total should refresh. Verify the audit row with `SELECT submission_id, question_label, old_marks, new_marks, reason, changed_by, changed_at FROM mark_changes WHERE submission_id = '<submission UUID>' ORDER BY changed_at`.
3. Submit a value above the question maximum through the mark form or directly through `POST /api/my-reviews/{submissionId}/marks`; it must be refused.
4. Inspect the review JSON response and visible app fields for student identity such as roll number, name, branch, year, or section. The review detail exposes only the submission number, pages, transcription, AI marks, explanations, faculty marks, count status, and total. Page images can still visibly contain handwritten details; image masking is not part of this phase.
5. Sign in as a different Faculty member and request both the review detail and one of its page image URLs. Both requests must be refused (the server returns not found for a script not assigned to that account).

## Boundaries

- This phase adds the Faculty review detail, ordered page image access, an initial marking-run snapshot, current review marks, mark-change history with reasons, and recalculated running totals.
- It does not add final approval, post-approval corrections, roll call, CSV export, student result views, or masking of handwritten identifiers.

## Principles

- Applied: review reads and mark writes run through the review service and repositories; the assignment and mark rows are locked during changes; mark ranges and reasons are validated at the request and service boundaries and constrained in PostgreSQL where possible; updates and audit rows share a transaction; image and detail reads require active assignment ownership; responses contain no student identity fields; image names are never returned; pagination remains on the assignment list.
- Deviation: the existing `ResponseStatusException` error convention is reused. Reasons are limited to 500 characters. The active assignment stores the first successful marking-run ID and open time so later AI runs cannot replace the faculty snapshot, and reassignment carries that snapshot forward.
