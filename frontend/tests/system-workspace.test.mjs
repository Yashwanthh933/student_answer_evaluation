import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createServer } from "vite";

let server;
let SystemPage;
let workflow;

before(async () => {
  server = await createServer({ server: { middlewareMode: true, hmr: false, ws: false }, appType: "custom" });
  SystemPage = (await server.ssrLoadModule("/src/features/system/SystemPage.tsx")).SystemPage;
  workflow = await server.ssrLoadModule("/src/features/system/systemWorkflow.ts");
});
after(async () => { await server?.close(); });

const options = [
  { id: "option-a", provider: "Provider A", modelName: "Option A", canReadImages: true, apiKeyPresent: true },
  { id: "option-b", provider: "Provider B", modelName: "Option B", canReadImages: false, apiKeyPresent: false },
];

test("selection validation accepts available settings only", () => {
  const schema = workflow.modelSelectionSchema(options);
  assert.equal(schema.safeParse({ modelId: "option-a" }).success, true);
  for (const modelId of ["", "option-b", "unknown"]) {
    assert.equal(schema.safeParse({ modelId }).success, false);
  }
});

test("runtime metrics handle uptime and an unbounded heap", () => {
  assert.equal(workflow.formatUptime(3_661_000), "1h 1m 1s");
  assert.equal(workflow.formatMemory(1024 * 1024), "1.0 MB");
  assert.equal(workflow.formatMemory(-1), "Unlimited");
});

test("system workspace renders health, runtime metrics and model availability", () => {
  const client = new QueryClient();
  client.setQueryData(["system", "health"], { status: "UP", components: { db: { status: "DOWN" } } });
  client.setQueryData(["system", "runtime"], {
    uptimeMillis: 1000, heapUsedBytes: 1024, heapCommittedBytes: 2048, heapMaxBytes: 1048576, availableProcessors: 4,
  });
  client.setQueryData(["system", "models"], { models: options, selectedModelId: "option-a" });
  const markup = renderToStaticMarkup(createElement(QueryClientProvider, { client }, createElement(SystemPage)));
  assert.match(markup, /PostgreSQL/);
  assert.match(markup, /DOWN/);
  assert.match(markup, /Available processors/);
  assert.match(markup, /Unavailable in this environment/);
  assert.match(markup, /Save selection/);
});
