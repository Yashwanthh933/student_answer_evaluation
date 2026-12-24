import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { createServer } from "vite";

let server;
let ReviewsPage;
let ReviewDetailPage;
let reviewMarkSchema;
let reviewWorkflow;

before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  ReviewsPage = (await server.ssrLoadModule("/src/features/reviews/ReviewsPage.tsx")).ReviewsPage;
  ReviewDetailPage = (await server.ssrLoadModule("/src/features/reviews/ReviewDetailPage.tsx")).ReviewDetailPage;
  reviewMarkSchema = (await server.ssrLoadModule("/src/lib/forms/markChangeSchema.ts")).markChangeSchema;
  reviewWorkflow = await server.ssrLoadModule("/src/features/reviews/reviewWorkflow.ts");
});
after(async () => { await server?.close(); });

function render(component, entries, props = {}) {
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } });
  for (const [key, value] of entries) client.setQueryData(key, value);
  const originalError = console.error;
  console.error = (...args) => {
    if (typeof args[0] === "string" && args[0].startsWith("Warning: useLayoutEffect does nothing on the server")) return;
    originalError(...args);
  };
  try {
    return renderToStaticMarkup(createElement(QueryClientProvider, { client },
      createElement(MemoryRouter, null, createElement(component, props))));
  } finally { console.error = originalError; }
}

test("final mark corrections require a reason and stay within the question maximum", () => {
  const schema = reviewMarkSchema(4);
  assert.equal(schema.safeParse({ marks: "2.5", reason: "Checked the answer" }).success, true);
  assert.equal(schema.safeParse({ marks: "0", reason: "No answer" }).success, true);
  for (const marks of ["", "-1", "4.1", "not a number"]) {
    assert.equal(schema.safeParse({ marks, reason: "Reason" }).success, false);
  }
  assert.equal(schema.safeParse({ marks: "2", reason: " " }).success, false);
  assert.equal(schema.safeParse({ marks: "2", reason: "x".repeat(501) }).success, false);
});

test("review list links to the workspace and distinguishes finalized results", () => {
  const markup = render(ReviewsPage, [[["reviews", "list", 0], {
    page: 0, pageSize: 20, totalItems: 2, totalPages: 1, items: [
      { submissionNumber: "script-1", examName: "Mid Term", subjectName: "Math", status: "IN_REVIEW" },
      { submissionNumber: "script-2", examName: "Final", subjectName: "Physics", status: "FINALIZED" },
    ],
  }]]);
  assert.match(markup, /workspace\/my-reviews\/script-1/);
  assert.match(markup, /Open review/);
  assert.match(markup, /View result/);
  assert.match(markup, /Finalized/);
});

test("review detail shows the two-column script and batch marking workspace", () => {
  const markup = render(ReviewDetailPage, [[["reviews", "detail", "script-1"], {
    submissionNumber: "script-1", status: "IN_REVIEW", totalAwarded: 2, totalMaximum: 4,
    choiceRulesApplied: true, newerAiResultExists: true,
    pages: [{ pageNumber: 1, imageUrl: "/api/my-reviews/script-1/pages/1/image" }],
    questions: [{ question: "Q1", transcribedText: "Example answer", aiMarks: 2, maximumMarks: 4,
      currentMarks: 2, explanation: "Example explanation", source: "AI", countedUnderChoiceRules: true }],
  }]], { id: "script-1" });
  assert.match(markup, /review-workspace-grid/);
  assert.match(markup, /Final marks/);
  assert.match(markup, /AI 2 \/ 4/);
  assert.match(markup, /step="0.25"/);
  assert.match(markup, /Submit Final Marks/);
  assert.match(markup, /Submission page 1/);
  assert.match(markup, /A newer AI result exists/);
  assert.doesNotMatch(markup, /Example answer|Example explanation|Reason for change|Current mark source|Save mark/);
});

test("batch mark workflow validates ranges and treats empty marks as zero", () => {
  const detail = {
    totalAwarded: 3.5, totalMaximum: 4,
    questions: [
      { question: "Q1", currentMarks: 2, maximumMarks: 4, countedUnderChoiceRules: true },
      { question: "Q2", currentMarks: 3, maximumMarks: 4, countedUnderChoiceRules: false },
    ],
  };
  assert.equal(reviewWorkflow.markInputError(undefined, 4), null);
  assert.match(reviewWorkflow.markInputError("", 4), /submitted as 0/);
  assert.match(reviewWorkflow.markInputError("4.1", 4), /between 0 and 4/);
  assert.equal(reviewWorkflow.hasOutOfRangeMark(detail.questions, { Q1: "", Q2: "4" }), false);
  assert.equal(reviewWorkflow.hasOutOfRangeMark(detail.questions, { Q1: "4.1" }), true);
  assert.equal(reviewWorkflow.liveReviewTotal(detail, { Q1: "2.5", Q2: "4" }), 4);
  assert.deepEqual(reviewWorkflow.batchMarks(detail.questions, { Q1: "", Q2: "4" }), [
    { question: "Q1", marks: 0 }, { question: "Q2", marks: 4 },
  ]);
});
