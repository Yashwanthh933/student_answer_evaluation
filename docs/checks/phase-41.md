# Phase 41: Approve final marks and corrections

## Run

Set up PostgreSQL and the app environment as described in [README](../../README.md). Run the automated checks:

~~~sh
mvn test
~~~

Start the app with `mvn spring-boot:run`. Use an Exam Controller to assign a successfully marked script to a Faculty member. The exam must have a rubric and the review must contain marks for every rubric question.

## Check

1. Sign in as the assigned Faculty member, open the script, and choose **Approve final marks**. The script should show as **FINALIZED** in **My reviews**. Reopen it and confirm the marks are read-only. Directly submit a faculty mark change; the server must refuse it.
2. As Exam Controller, open **Exams**, expand the assignment list, and open the finalized result. Correct one mark with a reason. Confirm the total and counted status update, and the history shows old marks, new marks, actor, time, and reason. Verify the stored rows with:

   ~~~sql
   SELECT question_label, marks, maximum_marks, counted FROM final_marks
   WHERE submission_id = '<submission UUID>' ORDER BY question_label;
   SELECT total_marks, maximum_total, approved_by, approved_at, updated_by, updated_at
   FROM final_totals WHERE submission_id = '<submission UUID>';
   SELECT change.question_label, change.old_marks, change.new_marks, actor.username,
          change.changed_at, change.reason
   FROM mark_changes change JOIN users actor ON actor.id = change.changed_by
   WHERE change.submission_id = '<submission UUID>' ORDER BY change.changed_at, change.id;
   ~~~

3. Try approval on a review missing one rubric question and on an exam with no saved rubric. Both approvals must be refused with a clear message.
4. Sign in as Super Admin. On **Read and mark answer scripts**, open the submission and choose **View approved final marks**. The result and history should load, with no approve or correction controls.

## Boundaries

- This phase adds final approval, final marks and totals, read-only result viewing, and Exam Controller corrections with a shared change history.
- It does not add roll call, CSV export, student result views, or notifications.

## Principles

- Applied: approval and correction are transactional; final rows and totals are unique per submission; PostgreSQL enforces mark ranges and required actors/timestamps; approval checks the signed-in Faculty assignment and complete rubric structure; only Exam Controllers can correct after approval; Super Admin result views are read-only; result responses contain no student identity; rubric text is snapshotted with final totals.
- Deviation: approval uses the rubric currently saved for the exam and stores its exact text with the final total; corrections recalculate using that saved rubric and the exam's current choice rules. The existing `ResponseStatusException` convention handles clear refusal messages.
