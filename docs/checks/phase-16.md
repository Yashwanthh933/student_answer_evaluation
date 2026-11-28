## Check

Use a submission with a successful reading, a question paper with a saved rubric, and two image-capable models available in **Model settings**. Set the API keys for both providers in the Terminal environment before starting the app, following **Check Phase 9**. At least one earlier no-rubric marking run from Module 3 should exist for the same submission.

1. Sign in as the Examination Controller and open **Read and mark scripts**, select the submission and paper, then press **Mark with rubric** using model A.
2. In a separate Super Admin session, open **Model settings**, choose model B, and save. Return to the Examination Controller session, choose the paper again, and press **Mark with rubric**.
3. Confirm the latest result names model B. Under **Previous marking runs**, open model A's older run; it should replace the current result by itself. Its history entry shows **Rubric**, model, and time.
4. Open an older Module 3 run from the same **Previous marking runs** list. Its entry should show **No rubric**, model, and time, and its result should replace the current one by itself.

The history uses the `run_type` already saved with each marking run; Phase 16 needs no database migration.

## Boundaries

Built: one newest-first history list for rubric and no-rubric runs, with each entry labeled by run kind, model, and time; the latest result remains the default and older results open one at a time.

Not built in Phase 16: side-by-side results, scores or model rankings, rubric editing history, faculty review or mark changes, or Phase 17 and later features.
