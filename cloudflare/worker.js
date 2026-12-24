const DEFAULT_INSTANCES = [
  "https://baresearch.org/",
  "https://search.chocolatemoo53.com/"
];

const MAX_QUERY_LENGTH = 180;
const MAX_RESULTS = 20;
const MAX_RESPONSE_CHARS = 1_500_000;
const REQUEST_TIMEOUT_MS = 7_000;
const CACHE_TTL_SECONDS = 45;
const RATE_WINDOW_MS = 60_000;
const RATE_MAX_REQUESTS = 30;
const requestWindows = new Map();

function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
      "access-control-allow-methods": "GET, OPTIONS",
      "access-control-allow-headers": "content-type",
      "x-content-type-options": "nosniff",
      ...extraHeaders
    }
  });
}

function getClientKey(request) {
  return request.headers.get("CF-Connecting-IP") || "unknown";
}

function isRateLimited(request, now = Date.now()) {
  const key = getClientKey(request);
  const current = requestWindows.get(key);
  if (!current || now - current.startedAt >= RATE_WINDOW_MS) {
    requestWindows.set(key, { startedAt: now, count: 1 });
    if (requestWindows.size > 2_000) {
      for (const [ip, window] of requestWindows) {
        if (now - window.startedAt >= RATE_WINDOW_MS) requestWindows.delete(ip);
      }
    }
    return false;
  }
  current.count += 1;
  return current.count > RATE_MAX_REQUESTS;
}

function parseInstances(value) {
  const candidates = (value || DEFAULT_INSTANCES.join(","))
    .split(",")
    .map((item) => item.trim())
    .filter(Boolean);

  const safe = [];
  for (const candidate of candidates) {
    try {
      const url = new URL(candidate);
      if (url.protocol !== "https:" || !url.hostname || url.username || url.password) continue;
      if (url.pathname !== "/" || url.search || url.hash) continue;
      const normalized = url.origin + "/";
      if (!safe.includes(normalized)) safe.push(normalized);
    } catch {
      // Ignore malformed operator configuration.
    }
  }
  return safe.slice(0, 6);
}

function isPublicHttpsUrl(target) {
  if (target.protocol !== "https:" || !target.hostname || target.username || target.password) return false;
  const host = target.hostname.toLowerCase().replace(/^\\[|\\]$/g, "");
  if (
    host === "localhost" || host.endsWith(".localhost") ||
    host.endsWith(".local") || host.endsWith(".lan") ||
    host.endsWith(".home") || host === "metadata.google.internal"
  ) return false;
  if (host.includes(":")) {
    if (host === "::1" || host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")) return false;
  }
  const octets = host.split(".");
  if (octets.length === 4 && octets.every((part) => /^\\d+$/.test(part))) {
    const [a, b, c, d] = octets.map(Number);
    if ([a, b, c, d].some((part) => part < 0 || part > 255)) return false;
    if (
      a === 0 || a === 10 || a === 127 || a >= 224 ||
      (a === 169 && b === 254) ||
      (a === 172 && b >= 16 && b <= 31) ||
      (a === 192 && b === 168) ||
      (a === 100 && b >= 64 && b <= 127)
    ) return false;
  }
  return true;
}

function normalizeResults(payload, instance) {
  if (!payload || !Array.isArray(payload.results)) return [];
  const seen = new Set();
  const normalized = [];

  for (const item of payload.results) {
    if (!item || typeof item.title !== "string" || typeof item.url !== "string") continue;
    const title = item.title.trim();
    let target;
    try {
      target = new URL(item.url);
    } catch {
      continue;
    }
    if (!isPublicHttpsUrl(target)) continue;
    if (title.length === 0 || seen.has(target.href)) continue;
    seen.add(target.href);

    const categories = Array.isArray(item.categories)
      ? item.categories.filter((value) => typeof value === "string").slice(0, 3).join("، ")
      : "";
    const engines = Array.isArray(item.engines)
      ? item.engines.filter((value) => typeof value === "string").slice(0, 4).join(", ")
      : "";

    normalized.push({
      title: title.slice(0, 180),
      category: categories || "وب",
      snippet: typeof item.content === "string" ? item.content.slice(0, 700) : "",
      url: target.href,
      source: engines || new URL(instance).hostname,
      external: true
    });
    if (normalized.length >= MAX_RESULTS) break;
  }
  return normalized;
}

async function fetchInstance(instance, query, fetchImpl = fetch) {
  const endpoint = new URL("search", instance);
  endpoint.searchParams.set("q", query);
  endpoint.searchParams.set("format", "json");
  endpoint.searchParams.set("language", "all");
  endpoint.searchParams.set("safesearch", "1");

  const response = await fetchImpl(endpoint.toString(), {
    method: "GET",
    headers: {
      "accept": "application/json",
      "user-agent": "PARS-Search/0.6 (+https://github.com/benyamin8372-hub/PARS_CHAT)"
    },
    redirect: "manual",
    signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS)
  });
  if (!response.ok) throw new Error(`instance returned HTTP ${response.status}`);

  const text = await response.text();
  if (text.length > MAX_RESPONSE_CHARS) throw new Error("instance response exceeded size limit");
  let payload;
  try {
    payload = JSON.parse(text);
  } catch {
    throw new Error("instance did not return JSON; JSON format may be disabled");
  }

  const results = normalizeResults(payload, instance);
  if (results.length === 0) throw new Error("instance returned no usable results");
  return results;
}

async function search(request, env) {
  const url = new URL(request.url);
  const query = (url.searchParams.get("q") || "").trim();
  if (!query) return json({ error: "عبارت جست‌وجو خالی است.", results: [] }, 400);
  if (query.length > MAX_QUERY_LENGTH) {
    return json({ error: "عبارت جست‌وجو بیش از حد طولانی است.", results: [] }, 400);
  }

  const cacheKey = new Request(`https://pars-cache.invalid/search?q=${encodeURIComponent(query)}`);
  if (typeof caches !== "undefined" && caches.default) {
    const cached = await caches.default.match(cacheKey);
    if (cached) {
      const headers = new Headers(cached.headers);
      headers.set("access-control-allow-origin", "*");
      return new Response(cached.body, { status: 200, headers });
    }
  }

  const instances = parseInstances(env.SEARXNG_INSTANCES);
  if (instances.length === 0) {
    return json({ error: "هیچ منبع جست‌وجوی HTTPS معتبری تنظیم نشده است.", results: [] }, 503);
  }

  const errors = [];
  for (const instance of instances) {
    try {
      const results = await fetchInstance(instance, query);
      const response = json({
        query,
        provider: "SearXNG",
        instance: new URL(instance).hostname,
        results
      }, 200, { "cache-control": `public, max-age=${CACHE_TTL_SECONDS}` });

      if (typeof caches !== "undefined" && caches.default) {
        await caches.default.put(cacheKey, response.clone());
      }
      return response;
    } catch (error) {
      errors.push(`${new URL(instance).hostname}: ${String(error.message || error).slice(0, 120)}`);
    }
  }

  return json({
    error: "در حال حاضر هیچ نمونه عمومی SearXNG پاسخ قابل استفاده نداد.",
    details: errors,
    results: []
  }, 502);
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "access-control-allow-origin": "*",
          "access-control-allow-methods": "GET, OPTIONS",
          "access-control-allow-headers": "content-type",
          "access-control-max-age": "86400"
        }
      });
    }
    if (request.method !== "GET") return json({ error: "Method not allowed" }, 405);
    const url = new URL(request.url);
    if (url.pathname === "/health") {
      return json({ status: "ok", provider: "SearXNG", configuredInstances: parseInstances(env.SEARXNG_INSTANCES).length });
    }
    if (url.pathname !== "/search") return json({ error: "Not found" }, 404);
    if (isRateLimited(request)) {
      return json({ error: "تعداد درخواست‌ها زیاد است. کمی بعد دوباره تلاش کن." }, 429, { "retry-after": "60" });
    }
    return search(request, env);
  }
};

export { fetchInstance, normalizeResults, parseInstances, isRateLimited, isPublicHttpsUrl };
