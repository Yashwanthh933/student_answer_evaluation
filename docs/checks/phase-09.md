## Check

The instructions sent with each request are editable in `config/transcription-instructions.txt`. Changes to this file are read for the next **Read pages** request. No extra software needs to be installed. Use the API key for the provider selected in **Model settings**, entered in the same Terminal window before starting the app. For example, for an OpenAI selection:

```sh
read -s OPENAI_API_KEY
export OPENAI_API_KEY
echo
mvn spring-boot:run
```

Use `GEMINI_API_KEY` for Google or `ANTHROPIC_API_KEY` for Anthropic. These are environment variables; the key is not put in the project files. Complete the database and demo-password setup from **Run** above in this Terminal window as well.

1. Use a real 3–5 page script already submitted through Module 1. Open `http://localhost:8080/`, sign in as the Examination Controller and open **Read and mark scripts**.
2. Select the submission. Confirm its pages appear in saved page-number order, then select **Read pages**. The transcription should appear beside the page images, grouped by the question numbers returned by the model.
3. With a model selected, replace its key with a wrong value in the Terminal environment and restart the app. For an OpenAI selection, for example, run `export OPENAI_API_KEY=not-a-valid-key` before restarting. Select **Read pages** again. The page should show a clear provider error, and **Read pages** should be available to retry.

Each request sends every page in page-number order as a JPEG resized to a longest side of at most 1600 pixels. Runs are stored in `transcription_runs`. To inspect the attempts for a submission:

```sh
psql -h localhost -U answer_app -d answer_scripts -c "SELECT provider, model_name, started_at, succeeded, raw_reply, parsed_answers, error_message FROM transcription_runs WHERE submission_id = 'PASTE_SUBMISSION_ID_HERE' ORDER BY started_at DESC;"
```

## Boundaries

Built: Examination Controller submission list, ordered page review, one-request image transcription using the saved model, editable instructions, stored successful and failed runs, and a side-by-side result view.

Not built in Phase 9: a list of older runs, model switching or comparisons, automatic reading after upload, roll-number or other metadata extraction, marking, question-paper reading, cloud storage, or image conversion.
