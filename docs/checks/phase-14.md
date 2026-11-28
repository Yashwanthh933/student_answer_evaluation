## Check

No API key or additional package is needed. Start PostgreSQL, then run the app using the **Run** setup above. Flyway creates the per-question-paper rubric table on startup. Sign in as the Examination Controller and open **Rubrics**. At least one question paper must already be uploaded.

1. Choose a paper and paste a rubric where one question's criteria do not add up to its stated maximum, for example:

   ```text
   Q1a (1 mark)
   - Defines the term: 0.5
   ```

   Save. The warning should name `Q1a`, but the text remains saved.
2. Change the criterion value to `1` and save. The total-marks warning should disappear.
3. Reload the page and select the same paper. The saved text should still appear, with its question number listed under **Question numbers covered**.
4. In a separate browser session, sign in as `scanner` and open `http://localhost:8080/rubric.html`. Access should be refused with **403 Forbidden**.

The rubric is stored as the latest exact text for each question paper in `question_paper_rubrics`. Warnings are recomputed from that saved text when the page loads.

## Boundaries

Built: an Examination Controller-only rubric page, per-paper rubric text replacement, warnings for unreadable lines, duplicate question numbers, and mismatched criterion totals, plus the saved question-number list.

Not built in Phase 14: AI-written rubrics, rubric versions or history, sending a rubric to a model, marking with a rubric, or Phase 15 features.
