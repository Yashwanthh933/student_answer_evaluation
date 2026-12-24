import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { createServer } from "vite";

let server;
let ExamsPage;
let QuestionPapersPage;
let ChoiceRulesPanel;

before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  ExamsPage = (await server.ssrLoadModule("/src/features/exams/ExamsPage.tsx")).ExamsPage;
  ChoiceRulesPanel = (await server.ssrLoadModule("/src/features/exams/ChoiceRulesPanel.tsx")).ChoiceRulesPanel;
  QuestionPapersPage = (await server.ssrLoadModule("/src/features/question-papers/QuestionPapersPage.tsx")).QuestionPapersPage;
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
  } finally {
    console.error = originalError;
  }
}

const exam = {
  id: "exam-1", name: "Mid Term 1", examType: "MID_TERM_1", regulation: "R25",
  subjectName: "Data Structures", subjectMappingId: "subject-1", courseCode: "CS101",
  branch: "CSE", year: 2, semester: 1, examDate: "2026-12-19", status: "OPEN",
  createdByUsername: "controller", createdAt: "2026-12-01T10:00:00Z", markingStructure: null,
};

test("exam workspace renders the form and saved exam", () => {
  const markup = render(ExamsPage, [
    [["exams", "scope"], { branchScoped: false, branch: null }],
    [["exams", "reference"], { branches: ["CSE"], years: [2], semesters: [1] }],
    [["exams", "list"], [exam]],
    [["exams", "offerings", "R25"], [{ id: "subject-1", branch: "CSE", year: 2, semester: 1, subjectName: "Data Structures", courseCode: "CS101" }]],
  ], "/workspace/exams");
  assert.match(markup, /Create an exam/);
  assert.match(markup, /Academic year/);
  assert.match(markup, /Data Structures/);
  assert.match(markup, /Question paper/);
  assert.match(markup, /Marking structure and choice rules/);
});

test("branch controller sees the assigned branch and branch-specific exam actions", () => {
  const markup = render(ExamsPage, [
    [["exams", "scope"], { branchScoped: true, branch: "CSE" }],
    [["exams", "reference"], { branches: ["CSE"], years: [2], semesters: [1] }],
    [["exams", "list"], [exam]],
    [["exams", "offerings", "R25"], [{ id: "subject-1", branch: "CSE", year: 2, semester: 1, subjectName: "Data Structures", courseCode: "CS101" }]],
  ], "/workspace/exams");
  assert.match(markup, /Manage examinations for CSE/);
  assert.match(markup, /Marking structure and choice rules/);
  assert.doesNotMatch(markup, /Final marks export/);
});

test("choice rule panel explains the existing format with the Deep Learning example", () => {
  const markup = render(ChoiceRulesPanel, [], "/workspace/exams", { examId: "exam-1", structure: null });
  assert.match(markup, /comma-separated question labels/);
  assert.match(markup, /best N/);
  assert.match(markup, /Q2, Q3, Q4, Q5, Q6: best 3/);
  assert.match(markup, /Items outside a choice rule are compulsory/);
});

test("question-paper workspace renders the selected exam and paper history", () => {
  const paper = { id: "paper-1", examId: "exam-1", displayFilename: "midterm.pdf", uploadedAt: "2026-12-01T10:00:00Z", replaced: false };
  const markup = render(QuestionPapersPage, [
    [["exams", "paper-list"], [exam]],
    [["exams", "paper-state", "exam-1"], { current: paper, history: [paper] }],
  ], "/workspace/question-papers?exam=exam-1");
  assert.match(markup, /Upload question paper/);
  assert.match(markup, /midterm\.pdf/);
  assert.match(markup, /Paper history/);
  assert.match(markup, /Current/);
});
