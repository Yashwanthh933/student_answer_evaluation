# Phase 38: Faculty role and assignment

## Run

Set up PostgreSQL and the app environment as described in [README](../../README.md). Run the tests:

~~~sh
mvn test
~~~

Start the app with `mvn spring-boot:run`. As Super Admin, create two enabled Faculty accounts. As Exam Controller, open **Exams** and expand **Assign for review** on an exam with successful marking runs.

## Check

1. With six successfully marked, unassigned submissions, select both faculty members and choose **Distribute**. Each should receive three submissions.
2. Reassign one submission. It should appear under the new faculty member, while its previous assignment remains inactive history in `review_assignments`. Check the history with `SELECT faculty_user_id, assigned_by, assigned_at, active FROM review_assignments WHERE submission_id = '<submission UUID>' ORDER BY assigned_at`.
3. Sign in as Faculty A and open **My reviews**. Only A's active assignments should appear; Faculty B's submission number must not appear in A's response or list.
4. A Scanner and the Super Admin cannot load the assignment panel or call its assignment endpoints. A Faculty member cannot call the Exam Controller assignment endpoints.

## Boundaries

- This phase adds faculty accounts, exam assignment and reassignment, and the faculty assignment list.
- It does not add the review detail screen, mark changes, approval, roll call, or export.

## Principles

- Applied: the `review_assignments` table records actor and time, a partial unique index permits one active assignment per submission, and transactions lock the exam while distributing. Services validate enabled roles and assign only submissions with a successful marking run. Assignment lists are paginated and the faculty list contains no student identity. PostgreSQL tests cover assignment history and database constraints.
- Deviation: review status is `ASSIGNED` for every row in this phase; `IN_REVIEW` and `FINALIZED` are shown only after later phases add those states. Each distribution batch starts with the first selected faculty member, in display-name and username order. Errors use the existing `ResponseStatusException` convention because the app has no shared feature-exception handler.
