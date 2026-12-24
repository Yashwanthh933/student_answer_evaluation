import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { MemoryRouter } from "react-router-dom";
import { createServer } from "vite";

let server;
let UsersPage;
let ChangePasswordPage;
let FacultyPage;
let navigation;

before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  UsersPage = (await server.ssrLoadModule("/src/features/users/UsersPage.tsx")).UsersPage;
  ChangePasswordPage = (await server.ssrLoadModule("/src/features/account/ChangePasswordPage.tsx")).ChangePasswordPage;
  FacultyPage = (await server.ssrLoadModule("/src/features/faculty/FacultyPage.tsx")).FacultyPage;
  navigation = (await server.ssrLoadModule("/src/lib/auth/navigation.ts")).NAVIGATION;
});
after(async () => { await server?.close(); });

function render(component, entries = []) {
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } });
  for (const [key, value] of entries) client.setQueryData(key, value);
  const originalError = console.error;
  console.error = (...args) => {
    if (typeof args[0] === "string" && args[0].startsWith("Warning: useLayoutEffect does nothing on the server")) return;
    originalError(...args);
  };
  try {
    return renderToStaticMarkup(createElement(QueryClientProvider, { client },
      createElement(MemoryRouter, null, createElement(component))));
  } finally { console.error = originalError; }
}

test("Super Admin user workspace shows creation, account actions and audit history", () => {
  const markup = render(UsersPage, [
    [["users", "list"], [{ id: "user-1", username: "scanner-a", displayName: "Scanner A", role: "SCANNER",
      branchScope: null, enabled: true, mustChangePassword: false, createdByUsername: "admin",
      createdAt: "2026-12-01T10:00:00Z", lastLoginAt: null }]],
    [["users", "activity"], [{ actorUsername: "admin", action: "USER_CREATED", targetUsername: "scanner-a",
      createdAt: "2026-12-01T10:00:00Z" }]],
  ]);
  assert.match(markup, /Create a user/);
  assert.match(markup, /Reset password/);
  assert.match(markup, /Recent account activity/);
  assert.match(markup, /scanner-a/);
});

test("faculty workspace contains its CSV import and one-time credential area", () => {
  const markup = render(FacultyPage, [[[["faculty", "profiles"], []]]]);
  assert.match(markup, /Import faculty CSV/);
  assert.match(markup, /name,email/);
  assert.match(markup, /unique username is generated/);
  assert.match(markup, /Faculty profiles/);
});

test("password change is a React form and the user workspace is Super Admin only", () => {
  const markup = render(ChangePasswordPage);
  assert.match(markup, /Current password/);
  assert.match(markup, /Confirm new password/);
  assert.equal(navigation.SUPER_ADMIN.some((item) => item.key === "users"), true);
  assert.equal(navigation.EXAM_CONTROLLER.some((item) => item.key === "users"), false);
  assert.equal(navigation.BRANCH_EXAM_CONTROLLER.some((item) => item.key === "users"), false);
});
