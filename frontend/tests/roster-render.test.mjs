import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { createServer } from "vite";

let server;
let StudentsPage;
let FacultyPage;
let RosterTable;
before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  StudentsPage = (await server.ssrLoadModule("/src/features/students/StudentsPage.tsx")).StudentsPage;
  FacultyPage = (await server.ssrLoadModule("/src/features/faculty/FacultyPage.tsx")).FacultyPage;
  RosterTable = (await server.ssrLoadModule("/src/features/rosters/RosterTable.tsx")).RosterTable;
});
after(async () => { await server?.close(); });

function render(component, entries, path) {
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } });
  for (const [key, value] of entries) client.setQueryData(key, value);
  const originalError = console.error;
  console.error = (...args) => {
    if (typeof args[0] === "string" && args[0].startsWith("Warning: useLayoutEffect does nothing on the server")) return;
    originalError(...args);
  };
  try {
    return renderToStaticMarkup(createElement(QueryClientProvider, { client },
      createElement(MemoryRouter, { initialEntries: [path] }, createElement(component))));
  } finally { console.error = originalError; }
}

test("student workspace renders import controls and history while the directory loads", () => {
  const markup = render(StudentsPage, [
    [["students", "imports"], [{ id: "import-1", sourceFilename: "roster.csv", uploadedBy: "controller", uploadedAt: "2026-12-19T10:00:00Z",
      result: { addedCount: 1, updatedCount: 0, unchangedCount: 0, rejectedCount: 0, updated: [], rejected: [] } }]],
  ], "/workspace/students?search=TEST");
  assert.match(markup, /roster\.csv/);
  assert.match(markup, /Import students/);
});

test("roster table displays student records", () => {
  const markup = renderToStaticMarkup(createElement(RosterTable, {
    data: [{ id: "1", rollNumber: "TEST001", name: "Test Student" }],
    columns: [
      { accessorKey: "rollNumber", header: "Roll number" },
      { accessorKey: "name", header: "Name" },
    ],
    rowId: (student) => student.id,
    caption: "Student roster",
  }));
  assert.match(markup, /TEST001/);
  assert.match(markup, /Test Student/);
});

test("faculty roster shows profiles and its React CSV import form", () => {
  const markup = render(FacultyPage, [[["faculty", "profiles"], [
    { username: "faculty1", displayName: "Test Faculty", primaryDepartment: "CSE", email: "faculty@example.com",
      designation: "Professor", branch: "CSE", status: "ACTIVE", addedToBranchAt: "2026-12-19T10:00:00Z" },
  ]]], "/workspace/faculty");
  assert.match(markup, /Test Faculty/);
  assert.match(markup, /faculty@example.com/);
  assert.match(markup, /Professor/);
  assert.match(markup, /ACTIVE/);
  assert.match(markup, /Import faculty CSV/);
  assert.match(markup, /branch is taken from your account/);
  assert.match(markup, /username or email and the same password/);
  assert.match(markup, /All profiles in this branch/);
});
