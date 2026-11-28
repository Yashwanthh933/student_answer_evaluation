# Phase 27: Confirm the student after submitting

## Run

Start PostgreSQL and the application using the [README run instructions](../../README.md#run). Flyway adds the student link, identity status, confirmer, timestamp, and warning fields to submissions. Log in as a Scanner, choose an open exam, and submit a script.

## Check

1. Submit a script and type a valid roll number. The page shows the first image and the student's stored details. Confirm it; the submission is identified.
2. Type a roll number with one wrong character. It is not found, and the correct roll number is offered when it is within two edits and belongs to the exam's branch.
3. Check a student from a different branch or a different recorded year. The mismatch warning appears and confirmation requires its separate “Confirm anyway” checkbox.
4. Submit a second script for the same student and exam. The duplicate warning names the earlier submission and requires its own “Confirm anyway” checkbox.
5. Submit another script but leave it unconfirmed. “My submissions” shows “Needs student”, and its link opens the confirmation page.
6. Log in as a different Scanner and open the first Scanner's confirmation URL. The page/API must refuse access without revealing the student's information or image.

## Boundaries

- The scanner manually enters and confirms the roll number. No AI call or image reading is added.
- Suggestions use only students from the submission's exam branch, with edit distance at most two; at most three are shown.
- Branch and recorded-year mismatches and an existing same-exam submission are rechecked by the server at confirmation time. Each warning needs its own explicit acknowledgement.
- A submission not confirmed remains `SCANNED`; a confirmed submission becomes `IDENTIFIED` and records the student, confirmer, time, and warning flags.
- No student filters, automated processing, AI suggestion, or link correction is included; those belong to later phases.
