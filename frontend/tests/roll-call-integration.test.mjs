import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { createServer } from "vite";

let server;
let workflow;
let RollCallPage;
let SubmissionTable;
before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  workflow = await server.ssrLoadModule("/src/features/roll-call/rollCallWorkflow.ts");
  RollCallPage = (await server.ssrLoadModule("/src/features/roll-call/RollCallPage.tsx")).RollCallPage;
  SubmissionTable = (await server.ssrLoadModule("/src/features/submissions/SubmissionTable.tsx")).SubmissionTable;
});
after(async () => { await server?.close(); });

function render(component, props, entries, path) {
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

test("roll-call pagination handles invalid URLs and uses the largest section", () => {
  assert.equal(workflow.rollCallPage("2"), 2);
  for (const value of [null, "", "-1", "1.5", "999999999999"]) assert.equal(workflow.rollCallPage(value), 0);
  const page = (totalCount) => ({ totalCount, pageSize: 20 });
  assert.equal(workflow.rollCallPageCount({ missingStudents: page(5), duplicates: page(21),
    unlinkedSubmissions: page(0), outsideStudents: page(1) }), 2);
  assert.equal(workflow.submissionLink("exam-1", "script-1"), "/workspace/submissions?examId=exam-1&submission=script-1");
});

test("roll call displays counts and links to the matching submission", () => {
  const student = { id: "student-1", rollNumber: "TEST001", name: "Test Student", branch: "CSE", yearOfStudy: 4, section: "A" };
  const page = (items, totalCount = items.length) => ({ page: 0, pageSize: 20, totalCount, items });
  const markup = render(RollCallPage, {}, [
    [["submissions", "filters"], { exams: [{ id: "exam-1", name: "Mid Term 1", subjectName: "Deep Learning", branch: "CSE", year: 4 }] }],
    [["roll-call", "exam-1", 0], { examId: "exam-1", examName: "Mid Term 1", branch: "CSE", year: 4,
      expectedCount: 10, receivedCount: 9, missingStudents: page([student]), duplicates: page([]),
      unlinkedSubmissions: page([{ submissionId: "script-1", submittedAt: "2026-12-19T10:00:00Z" }]), outsideStudents: page([]) }],
    [["roll-call", "student", "exam-1", "student-1"], student],
  ], "/workspace/roll-call?examId=exam-1&studentId=student-1");
  assert.match(markup, /TEST001/);
  assert.match(markup, /Student details/);
  assert.match(markup, /Missing students/);
  assert.match(markup, /examId=exam-1&amp;submission=script-1/);
});

test("a linked submission opens when present in the server page", () => {
  const items = [{
    submissionId: "script-25", examId: "exam-1", examName: "Mid Term 1", subjectName: "Deep Learning",
    branch: "CSE", year: 4, semester: 1, scannerName: "Scanner", pageCount: 1,
    submittedAt: "2026-12-19T10:00:00Z", status: "SCANNED", studentRollNumber: null,
    branchYearMismatch: false, duplicateForExam: false,
  }];
  const markup = render(SubmissionTable, { items, scanner: false, canCorrect: false, selectedId: "script-25" }, [
    [["submissions", "pages", "script-25"], []],
  ], "/workspace/submissions?examId=exam-1&submission=script-25");
  assert.match(markup, /Page images/);
  assert.match(markup, /script-25/);
});
