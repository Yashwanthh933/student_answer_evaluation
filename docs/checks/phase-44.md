# Phase 44: Access and audit review

## Run

Start PostgreSQL and run the test suite from the project directory:

```sh
brew services start postgresql@18
mvn test
```

## Check

1. Run the tests. The access tests refuse Scanner and Super Admin writes, refuse Faculty access to another faculty member's review and image, verify faculty result responses omit student identity, and allow mark corrections only to the Exam Controller.
2. In a running app, sign in as two different Faculty users. Open a submission assigned to Faculty A, then sign in as Faculty B and try the same review and page-image URLs. The second user must be refused.
3. As Super Admin, try a faculty mark change, approval, assignment change, or final-mark correction. As Scanner, try to open a review or saved result. Each action must be refused. The Super Admin can still view finalized results read-only.
4. Approve a result, then try to change a mark as Faculty and as Super Admin; both must be refused. Make a correction as Exam Controller with a reason; it should succeed. Repeat without a reason; it must be refused.
5. Inspect PostgreSQL for one assignment and its mark changes:

   ```sql
   SELECT faculty_user_id, assigned_by, assigned_at, active
   FROM review_assignments WHERE submission_id = '<submission UUID>' ORDER BY assigned_at;

   SELECT question_label, old_marks, new_marks, reason, changed_by, changed_at
   FROM mark_changes WHERE submission_id = '<submission UUID>' ORDER BY changed_at;
   ```

   Each assignment and change must have an actor and timestamp. A mark change must have a nonblank reason.

## Boundaries

- No review, assignment, approval, or correction behavior was added in this phase; it verifies the existing Module 8 behavior.
- Manual checks against the running app and real scripts remain outstanding; see [UNVERIFIED.md](../UNVERIFIED.md).

## Engineering principles

- Applied: role checks remain at endpoints, ownership remains in the review service, and PostgreSQL tests verify stored audit fields and constraints.
- Deviation: none in this phase. The existing app-wide error-response convention was not changed as part of this access review.
