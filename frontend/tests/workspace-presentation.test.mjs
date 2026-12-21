import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { MemoryRouter } from "react-router-dom";
import { toast } from "sonner";
import { createServer } from "vite";

let server;
let SidebarLink;
let notifyErrorOnce;

before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  SidebarLink = (await server.ssrLoadModule("/src/components/layout/SidebarLink.tsx")).SidebarLink;
  notifyErrorOnce = (await server.ssrLoadModule("/src/lib/notifications.ts")).notifyErrorOnce;
});
after(async () => { await server?.close(); });

test("collapsed navigation links retain a name and show a tooltip label", () => {
  const originalError = console.error;
  console.error = (...args) => {
    if (typeof args[0] === "string" && args[0].startsWith("Warning: useLayoutEffect does nothing on the server")) return;
    originalError(...args);
  };
  try {
    const markup = renderToStaticMarkup(createElement(MemoryRouter, null,
      createElement(SidebarLink, { to: "/workspace/exams", label: "Exams", expanded: false,
        icon: createElement("svg", { "aria-hidden": true }), onNavigate: () => {} })));
    assert.match(markup, /aria-label="Exams"/);
    assert.match(markup, /class="sidebar-tooltip" aria-hidden="true">Exams/);
  } finally { console.error = originalError; }
});

test("repeated messages share a notification while different messages remain separate", () => {
  notifyErrorOnce("Example request failed");
  notifyErrorOnce("Example request failed");
  notifyErrorOnce("Another request failed");
  const messages = toast.getHistory().filter((item) => item.title === "Example request failed" || item.title === "Another request failed");
  assert.equal(messages.length, 2);
  assert.equal(messages[0].id, "error:Example request failed");
  assert.notEqual(messages[0].id, messages[1].id);
});
