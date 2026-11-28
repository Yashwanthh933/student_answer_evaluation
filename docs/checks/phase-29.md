# Phase 29: Student filters and Browse counts

## Run

Start PostgreSQL and the application using the [README run instructions](../../README.md#run). Import a small fake student list as in Phase 26, then create submissions as in Phase 27 so there are identified, unconfirmed, and flagged submissions.

## Check

1. On **Submissions**, try each new filter by itself: section, roll-number prefix, and identity status (Identified, Needs student, Flagged). Each should narrow the list to matching submissions. Then combine each with exam, subject, branch, year, or semester filters and confirm the results match all selected criteria.
2. Identified rows show the student's roll number, branch, recorded year, and section. Flagged rows identify whether the warning is a branch/year mismatch, a duplicate, or both. A Scanner sees only their own rows and student details.
3. On **Browse**, each exam shows identified and needs-student counts. Compare those counts with the matching submissions list. Branch, year, and semester totals should equal the sums of their exam rows. As a Scanner, the totals should cover only that Scanner's submissions.
4. Enter the beginning of a roll number. It should find matching submissions; entering a middle or ending substring alone should not.

## Boundaries

- The roll-number search is a prefix search after removing spaces and ignoring case.
- “Flagged” means a confirmed submission has a branch/year mismatch, a duplicate for the same exam, or both.
- Existing exam, subject, branch, year, and semester filters continue to combine with the new filters.
- This phase does not add AI roll-number reading, identity correction, or any cross-scanner access.
