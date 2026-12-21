import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { createServer } from "vite";

let server;
let ListPage;
let BrowsePage;
let BranchPage;

before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  ListPage = (await server.ssrLoadModule("/src/features/submissions/SubmissionListPage.tsx")).SubmissionListPage;
  BrowsePage = (await server.ssrLoadModule("/src/features/submissions/BrowseSubmissionsPage.tsx")).BrowseSubmissionsPage;
  BranchPage = (await server.ssrLoadModule("/src/features/submissions/BranchSubmissionsPage.tsx")).BranchSubmissionsPage;
});

after(async () => { await server?.close(); });

function render(component, props, entries, path) {
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } });
  for (const [key, value] of entries) client.setQueryData(key, value);
  // React Router uses layout effects in its client links. They are inert in this static render test.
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

const options = { exams: [], subjects: [], branches: ["CSE"], years: [4], semesters: [1], sections: [] };
const item = {
  submissionId: "12345678-0000-0000-0000-000000000001", examId: "exam", examName: "Mid Term 2",
  subjectName: "Deep Learning", branch: "CSE", year: 4, semester: 1, questionPaperName: "dl.pdf",
  scannerName: "Test scanner", pageCount: 3, submittedAt: "2026-12-01T10:00:00Z", status: "SCANNED",
  studentRollNumber: null, studentBranch: null, studentYear: null, studentSection: null,
  branchYearMismatch: false, duplicateForExam: false,
};

test("scanner list renders confirmation and hides administrative processing details", () => {
  const markup = render(ListPage, { scanner: true }, [
    [["submissions", "filters"], options],
    [["submissions", "list", "page=0&size=50"], {
      scanner: true, examController: false, submissions: [item], page: 0, size: 50, hasNext: false,
    }],
  ], "/workspace/my-submissions");
  assert.match(markup, /My submissions/);
  assert.match(markup, /Confirm student/);
  assert.doesNotMatch(markup, /Latest evaluator/);
});

test("browse renders counts and branch workspace renders year selection", () => {
  const markup = render(BrowsePage, { scanner: false }, [[["submissions", "browse"], {
    scanner: false, groups: [{ branch: "CSE", year: 4, semester: null, examId: "exam", examName: "Mid Term 2",
      subjectName: "Deep Learning", submissionCount: 3, identifiedCount: 2, needsStudentCount: 1 }],
  }]], "/workspace/browse");
  assert.match(markup, /CSE/);
  assert.match(markup, /3 submissions/);
  const branch = render(BranchPage, {}, [[["branch-submissions", "scope"], { branchScoped: true, branch: "CSE" }]],
    "/workspace/branch-submissions");
  assert.match(branch, /Branch submissions/);
  assert.match(branch, /Choose a year/);
});
