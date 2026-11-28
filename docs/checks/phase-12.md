## Check

Maven downloads Apache PDFBox 3.0.8 from the dependency declared in `pom.xml`; no separate Mac installation is needed. Build or start the app with Maven:

```sh
mvn -U spring-boot:run
```

Use a model with an image-reading capability and its API key in the Terminal environment, as shown in **Check Phase 9**. Use an existing submission with a successful reading from Module 2 and a sample question paper PDF uploaded by the Exam Controller.

1. Sign in as the Examination Controller and open **Read and mark scripts**. Select the submission and choose the sample question paper from the dropdown.
2. Press **Mark answers**. The result table should list the questions, maximum marks, marks awarded, and explanations. Unanswered questions should show 0.
3. Confirm no row is above its maximum and the displayed total equals the sum of the rows. The app computes the total from the saved rows.
4. Restart with a wrong API key for the selected provider, then mark again. The page should show a clear error and keep **Mark answers** available for retry.
5. In a separate browser session, sign in as `scanner` and try the marking page or `/api/marking/submissions/PASTE_SUBMISSION_ID_HERE/inputs`. Access should be refused with **403 Forbidden**.

Marking attempts, including failures, are stored in `marking_runs`. To inspect a submission's attempts:

```sh
psql -h localhost -U answer_app -d answer_scripts -c "SELECT provider, model_name, started_at, succeeded, reading_run_id, question_paper_id, raw_reply, parsed_marks, unassigned, error_message FROM marking_runs WHERE submission_id = 'PASTE_SUBMISSION_ID_HERE' ORDER BY started_at DESC;"
```

## Boundaries

Built: Examination Controller marking with the latest successful reading and a selected question paper, PDFBox rendering of paper pages as JPEG images capped at 1600 pixels on the longest side, one model request with those images and the stored answers, saved successful and failed runs, per-question results, unassigned answers, and an app-computed total.

Not built in Phase 12: rubrics, the answer-any-four rule, final total against the paper maximum, faculty review or mark changes, reports, dashboards, exports, or Phase 13's older marking-run list and model-switch repeat workflow.
