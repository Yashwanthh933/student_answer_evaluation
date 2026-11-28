## Check

No additional software is needed. Start PostgreSQL and run the app using the **Run** setup above. Flyway applies the marking-run metadata migration automatically. Marking needs an image-capable model selected in **Model settings** and that provider's API key set in the same Terminal window before `mvn spring-boot:run`, as shown in **Check Phase 9**.

1. Sign in as the Examination Controller and open **Read and mark scripts**. Select a submission that already has a successful reading. Choose a question paper with a saved rubric, then press **Mark with rubric**. Every paper question should have a result row, and explanations should name rubric criteria.
2. Open **Rubrics**, remove one question from that paper's rubric, save, and mark the same submission again. The missing question's explanation should start with **No rubric:**, and the notice above the result table should list that question.
3. Edit and save the paper's rubric again. Open the earlier successful rubric marking run under **Previous marking runs**. Expand **Rubric text used in this run** and confirm it still shows the original text from that run.
4. Restart the app with an invalid API key for the selected provider and mark again. The page should show a clear provider error, display no completed marks, and leave **Mark with rubric** available to retry.

The `marking_runs` table stores `run_type` and the exact `rubric_text` used for rubric runs. Existing rows are migrated as `no-rubric`; the earlier **Mark answers** action remains separate and unchanged.

## Boundaries

Built: a separate rubric-based marking action that sends the saved rubric, student answers, and question-paper page images together; a per-run exact rubric copy; missing-rubric notices; and the existing computed-total result table.

Not built in Phase 15: model switching and marking again from Phase 16, rubric generation or version history, faculty review or mark changes, model comparisons or rankings, or later phases.
