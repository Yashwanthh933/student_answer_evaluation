import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { createServer } from "vite";

let server;
let RubricsPage;
let ProcessingPage;
let EvaluationPage;
before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  RubricsPage = (await server.ssrLoadModule("/src/features/rubrics/RubricsPage.tsx")).RubricsPage;
  ProcessingPage = (await server.ssrLoadModule("/src/features/processing/ProcessingPage.tsx")).ProcessingPage;
  EvaluationPage = (await server.ssrLoadModule("/src/features/evaluation/EvaluationPage.tsx")).EvaluationPage;
});
after(async () => { await server?.close(); });

function render(component, entries, path, props = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } });
  for (const [key, value] of entries) client.setQueryData(key, value);
  const originalError = console.error;
  console.error = (...args) => {
    if (typeof args[0] === "string" && args[0].startsWith("Warning: useLayoutEffect does nothing on the server")) return;
    originalError(...args);
  };
  try {
    return renderToStaticMarkup(createElement(QueryClientProvider, { client },
      createElement(MemoryRouter, { initialEntries: [path] }, createElement(component, props))));
  } finally { console.error = originalError; }
}

test("rubric editor displays saved text and warnings", () => {
  const markup = render(RubricsPage, [
    [["rubrics", "exams"], [{ id: "exam-1", name: "Mid Term 1", subjectName: "Deep Learning", branch: "CSE", year: 4 }]],
    [["rubrics", "exam", "exam-1"], { rubricText: "Q1: Explain training", saved: true, updatedAt: null,
      questionNumbers: ["1"], warnings: ["Check question 2"], markingStructure: [] }],
  ], "/workspace/rubrics");
  assert.match(markup, /Q1: Explain training/);
  assert.match(markup, /Check question 2/);
  assert.match(markup, /Save rubric/);
});

test("processing monitor shows status and hides retry controls in read-only mode", () => {
  const job = { jobId: "job-1", submissionId: "script-1", examId: "exam-1", examName: "Mid Term 1",
    subjectName: "Deep Learning", branch: "CSE", year: 4, type: "READ", markMode: null, status: "FAILED",
    attempts: 1, modelProvider: null, modelName: null, failureReason: "Reading failed", createdAt: "2026-12-19T10:00:00Z",
    startedAt: null, finishedAt: null, runAfter: null, retried: false };
  const entries = [
    [["processing", "dashboard"], { canRetry: true, dashboard: { counts: { queued: 0, running: 0, succeeded: 0, failed: 1 }, exams: [] } }],
    [["processing", "jobs", ""], { canRetry: true, page: { page: 0, pageSize: 20, totalJobs: 1, jobs: [job] } }],
  ];
  const monitor = render(ProcessingPage, entries, "/workspace/processing", { readOnly: true });
  assert.match(monitor, /script-1/);
  assert.match(monitor, /Reading failed/);
  assert.doesNotMatch(monitor, />Retry</);
  const controller = render(ProcessingPage, entries, "/workspace/processing", { readOnly: false });
  assert.match(controller, />Retry</);
});

test("saved results show readings and marking without action buttons", () => {
  const reading = { id: "read-1", provider: "provider", modelName: "model", startedAt: "2026-12-19T10:00:00Z",
    succeeded: true, answers: [{ q: "1", text: "Training data" }], errorMessage: null };
  const marking = { ...reading, id: "mark-1", runType: "rubric", marks: [
    { q: "1", maxMarks: 2, marksAwarded: 1, explanation: "Partial explanation" },
  ], unassigned: [], rubricText: "Q1: Training", questionsWithoutRubric: [], totalAwarded: 1, totalMaximum: 2, scoredItems: [] };
  const entries = [
    [["evaluation", "submissions"], [{ submissionId: "script-1", pageCount: 1 }]],
    [["evaluation", "detail", "script-1"], { submissionId: "script-1", pages: [], latestRun: reading, runs: [reading] }],
    [["evaluation", "inputs", "script-1"], { examName: "Mid Term 1", subjectName: "Deep Learning", branch: "CSE",
      year: 4, semester: 1, legacyPlaceholder: false, submissionPaper: null, currentPaper: null,
      legacyPapers: [], rubricSaved: true, latestReading: reading }],
    [["evaluation", "latest", "script-1"], { latestRun: marking }],
    [["evaluation", "runs", "script-1"], [marking]],
  ];
  const markup = render(EvaluationPage, entries, "/workspace/saved-results?submission=script-1", { readOnly: true });
  assert.match(markup, /Training data/);
  assert.match(markup, /Partial explanation/);
  assert.match(markup, /Rubric text used in this run/);
  assert.doesNotMatch(markup, />Read pages<|>Mark with rubric<|>Mark without rubric</);
});
