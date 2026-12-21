import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { createServer } from "vite";

let server;
let FinalResultContent;
let FinalResultPage;

const result = {
  submissionNumber: "script-1", approvedBy: "Reviewer", approvedAt: "2026-12-19T10:00:00Z",
  totalAwarded: 2, totalMaximum: 4, canCorrect: true, facultyView: false,
  marks: [{ question: "Q1", marks: 2, maximumMarks: 4, counted: true }],
  history: [{ question: "Q1", oldMarks: 1, newMarks: 2, reason: "Checked answer",
    changedBy: "Reviewer", changedAt: "2026-12-19T10:00:00Z" }],
};

before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  FinalResultContent = (await server.ssrLoadModule("/src/features/final-marks/FinalResultContent.tsx")).FinalResultContent;
  FinalResultPage = (await server.ssrLoadModule("/src/features/final-marks/FinalResultPage.tsx")).FinalResultPage;
});
after(async () => { await server?.close(); });

test("final results show correction history and only render forms when enabled", () => {
  const readOnly = renderToStaticMarkup(createElement(FinalResultContent, { result }));
  assert.match(readOnly, /Checked answer/);
  assert.match(readOnly, /Total/);
  assert.doesNotMatch(readOnly, /Save correction/);
  const editable = renderToStaticMarkup(createElement(FinalResultContent, {
    result, onCorrect: async () => {}, showHistory: true,
  }));
  assert.match(editable, /Correct Q1/);
  assert.match(editable, /Save correction/);
  const withoutCorrections = renderToStaticMarkup(createElement(FinalResultContent, {
    result: { ...result, canCorrect: false }, onCorrect: async () => {},
  }));
  assert.doesNotMatch(withoutCorrections, /Save correction/);
});

test("the correction page shows the result and a link back to the workspace", () => {
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } });
  client.setQueryData(["evaluation", "final", "script-1"], result);
  const markup = renderToStaticMarkup(createElement(QueryClientProvider, { client },
    createElement(MemoryRouter, null, createElement(FinalResultPage, { id: "script-1", backTo: "exams" }))));
  assert.match(markup, /Approved result/);
  assert.match(markup, /workspace\/exams/);
  assert.match(markup, /Save correction/);
  assert.match(markup, /Correction history/);
});

test("a missing final result has an empty state", () => {
  const client = new QueryClient();
  client.setQueryData(["evaluation", "final", "script-1"], null);
  const markup = renderToStaticMarkup(createElement(QueryClientProvider, { client },
    createElement(MemoryRouter, null, createElement(FinalResultPage, { id: "script-1", backTo: "read-mark" }))));
  assert.match(markup, /Final marks have not been approved/);
});
