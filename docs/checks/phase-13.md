## Check

Set API keys for both image-capable models you plan to use in the Terminal environment, following the pattern in **Check Phase 10**. No new package or key type is needed.

1. Sign in as the Examination Controller and open **Read and mark scripts**, select a submission that already has a successful reading, choose its question paper, and press **Mark answers** with model A selected.
2. In a separate Super Admin session, open **Model settings**, select model B, and save. Return to the Examination Controller session, select the same submission and question paper, and press **Mark answers**.
3. Confirm the latest result shows model B's name and time. Under **Previous marking runs**, open model A's earlier result. It should appear by itself; the two result tables are not shown together.

Every attempt remains in `marking_runs`; Phase 13 adds only the newest-first run list and an endpoint to open one saved result. No database migration is needed.

## Boundaries

Built: each marking attempt remains saved with its model and time, the latest result opens by default, and older runs appear in a newest-first list and open one at a time.

Not built in Phase 13: side-by-side result views, scores, model ranking, rubrics, faculty review, or mark changes.
