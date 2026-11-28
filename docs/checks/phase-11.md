## Check

No new software or API key is needed for this phase. Flyway adds the display filename column when the app starts.

1. Sign in as the Examination Controller and open **Read and mark scripts**. Select a submission that has no successful reading. Its **Mark answers** section should say **Read the pages first** and show no marking button.
2. Select a submission with a successful reading, and confirm a question paper has been uploaded by the Exam Controller. The section should show the latest successful reading and a dropdown listing papers by file name and upload time.
3. In a separate private browser session, sign in as `scanner` and open `http://localhost:8080/transcription.html`. Access should be refused with **403 Forbidden**.
4. Selecting a paper only chooses it in the current page. Phase 11 does not send it or the reading to a model.

## Boundaries

Built: an Examination Controller marking-input section showing the latest successful reading and a per-visit question-paper selector.

Not built in Phase 11: a **Mark answers** action, PDF-to-image conversion, model requests for marking, saved marking results, rubrics, mark totals, or Phase 12 features.
