import test from "node:test";
import assert from "node:assert/strict";
import worker, { fetchInstance, normalizeResults, parseInstances } from "./worker.js";

test("only accepts HTTPS origin instance URLs", () => {
  assert.deepEqual(parseInstances("https://one.example/,http://bad.example/,https://user:pass@bad.example/"), [
    "https://one.example/"
  ]);
});

test("normalizes SearXNG result fields and removes unsafe URLs", () => {
  const results = normalizeResults({
    results: [
      { title: "Example", url: "https://example.org/a", content: "summary", engines: ["duckduckgo"], categories: ["general"] },
      { title: "Duplicate", url: "https://example.org/a" },
      { title: "Unsafe", url: "javascript:alert(1)" },
      { title: "", url: "https://example.org/empty" }
    ]
  }, "https://search.example/");
  assert.equal(results.length, 1);
  assert.equal(results[0].title, "Example");
  assert.equal(results[0].snippet, "summary");
  assert.equal(results[0].source, "duckduckgo");
});

test("fetchInstance requests JSON from the SearXNG search endpoint", async () => {
  let requested;
  const result = await fetchInstance("https://search.example/", "پارس", async (url, options) => {
    requested = { url, options };
    return new Response(JSON.stringify({
      results: [{ title: "PARS", url: "https://example.org/pars", content: "Search result" }]
    }), { status: 200, headers: { "content-type": "application/json" } });
  });
  assert.match(requested.url, /format=json/);
  assert.match(requested.url, /q=%D9%BE%D8%A7%D8%B1%D8%B3/);
  assert.equal(requested.options.redirect, "manual");
  assert.equal(result[0].title, "PARS");
});

test("health and unknown routes work without external services", async () => {
  const health = await worker.fetch(new Request("https://pars.example/health"), { SEARXNG_INSTANCES: "https://one.example/" });
  assert.equal(health.status, 200);
  assert.equal((await health.json()).status, "ok");

  const missing = await worker.fetch(new Request("https://pars.example/nope"), {});
  assert.equal(missing.status, 404);
});

test("search falls back when the first instance fails", async () => {
  const originalFetch = globalThis.fetch;
  let calls = 0;
  globalThis.fetch = async () => {
    calls += 1;
    if (calls === 1) return new Response("no json here", { status: 200 });
    return new Response(JSON.stringify({
      results: [{ title: "Fallback", url: "https://example.org/fallback", content: "ok" }]
    }), { status: 200 });
  };
  try {
    const response = await worker.fetch(
      new Request("https://pars.example/search?q=hello", { headers: { "CF-Connecting-IP": "198.51.100.40" } }),
      { SEARXNG_INSTANCES: "https://first.example/,https://second.example/" }
    );
    assert.equal(response.status, 200);
    const payload = await response.json();
    assert.equal(payload.instance, "second.example");
    assert.equal(payload.results[0].title, "Fallback");
  } finally {
    globalThis.fetch = originalFetch;
  }
});
