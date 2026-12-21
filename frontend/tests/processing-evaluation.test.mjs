import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createServer } from "vite";

let server;
let processing;
let evaluation;
before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  processing = await server.ssrLoadModule("/src/features/processing/processingWorkflow.ts");
  evaluation = await server.ssrLoadModule("/src/features/evaluation/evaluationWorkflow.ts");
});
after(async () => { await server?.close(); });

test("processing filters round trip and ignore invalid values", () => {
  const filters = processing.processingFilters(new URLSearchParams("status=FAILED&type=MARK&examId=exam-1&page=2"));
  assert.deepEqual(filters, { status: "FAILED", type: "MARK", examId: "exam-1", page: 2 });
  assert.equal(processing.processingQuery(filters), "status=FAILED&type=MARK&examId=exam-1&page=2");
  assert.deepEqual(processing.processingFilters(new URLSearchParams("status=unknown&type=other&page=-1")),
    { status: "", type: "", examId: "", page: 0 });
});

test("only failed jobs that have not been retried offer a retry", () => {
  assert.equal(processing.jobCanRetry("FAILED", false, true), true);
  assert.equal(processing.jobCanRetry("FAILED", true, true), false);
  assert.equal(processing.jobCanRetry("FAILED", false, false), false);
  assert.equal(processing.jobCanRetry("RUNNING", false, true), false);
  assert.equal(processing.jobIsFinished("SUCCEEDED"), true);
  assert.equal(processing.jobIsFinished("FAILED"), true);
  assert.equal(processing.jobIsFinished("QUEUED"), false);
});

test("marking needs a reading, a paper and, for rubric marking, a saved rubric", () => {
  const inputs = { legacyPlaceholder: false, submissionPaper: { id: "saved" }, currentPaper: { id: "current" },
    legacyPapers: [], latestReading: { succeeded: true }, rubricSaved: false };
  assert.equal(evaluation.markingPaper(inputs, ""), "saved");
  assert.equal(evaluation.canMark(inputs, "", false), true);
  assert.equal(evaluation.canMark(inputs, "", true), false);
  assert.equal(evaluation.canMark({ ...inputs, rubricSaved: true }, "", true), true);
  assert.equal(evaluation.canMark({ ...inputs, latestReading: null }, "", false), false);
  assert.equal(evaluation.canMark({ ...inputs, submissionPaper: null, currentPaper: null }, "", false), false);
});

test("older submissions require a selected paper from their own list", () => {
  const inputs = { legacyPlaceholder: true, legacyPapers: [{ id: "old" }], latestReading: { succeeded: true }, rubricSaved: true };
  assert.equal(evaluation.markingPaper(inputs, "other"), null);
  assert.equal(evaluation.canMark(inputs, "", true), false);
  assert.equal(evaluation.canMark(inputs, "old", true), true);
});

test("reading groups answer fragments by question in their original order", () => {
  const run = { answers: [{ q: "1", text: "First" }, { q: "2", text: "Second" }, { q: "1", text: "Continued" }] };
  assert.deepEqual(evaluation.groupReadingAnswers(run), [
    { question: "1", texts: ["First", "Continued"] }, { question: "2", texts: ["Second"] },
  ]);
});
