# Phase 26: Student list import

## Run

Start PostgreSQL and the application using the [README run instructions](../../README.md#run). Flyway creates the student and import-history tables at startup. Log in with an `EXAM_CONTROLLER` account and open **Students** from Exams or Question papers.

Before importing the college export, edit `config/student-list-columns.json` so each value exactly matches its corresponding CSV heading. The defaults are placeholders. The file-size limit is 15 MB; export Excel workbooks to CSV first.

## Check

1. Import a CSV containing about 10 fake students from 2 branches and 2 years, mixed together. The summary should show 10 added.
2. Import the same file again. It should show 10 unchanged.
3. Change one student's section and another student's name, then import. It should show 2 updated and display old and new values for each.
4. Change one existing student's branch and import. That row should be rejected as a branch conflict.
5. Add a row with an unknown branch and one with an invalid year. Both should be rejected with the reason. A row with an empty year should be accepted.
6. Import a second file containing new students. They should be added, and the first file's students should remain.
7. Confirm the student list total, roll-number search, and import history entries show the expected students, uploader, timestamp, filename, and counts.
8. Log in as the Exam Controller and confirm the page and API work. Log in as Super Admin and as Scanner separately; each must be refused access to `/students.html` and `/api/students`.

## Boundaries

- One mixed CSV import only; there is no branch or year picker for a file.
- Required columns are roll number and branch. Name, year and section are optional.
- Roll numbers are uppercase with all whitespace removed. Sections are trimmed and uppercased. Year accepts 1–4, I–IV, or 1st–4th, with or without “Year”. Branches must match `config/reference-data.json`, ignoring case.
- Re-imports add, update, keep unchanged, or reject a changed-branch conflict. They never delete students or replace the list.
- This phase does not identify a student on a submission, read a roll number from an image, or offer section filters; those belong to later phases.
