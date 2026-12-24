# PARS Cloud Search Gateway

This Worker gives the PARS Android app one stable HTTPS endpoint while querying public SearXNG instances behind the scenes. The Worker itself is serverless: it does not need your PC, phone, or a separately managed VPS to remain online.

## What it does

- `GET /health`: reports whether the Worker is reachable and how many upstream instances are configured.
- `GET /search?q=...`: queries configured SearXNG instances in order and falls back when one fails.
- Normalizes SearXNG results into the JSON shape already understood by PARS.
- Uses short edge caching, HTTPS-only upstreams, response-size limits, timeouts, result URL validation, and a best-effort per-isolate rate limit.
- Does not store search history or require an API key.

## Deploy

1. Create a free Cloudflare account and open Workers & Pages.
2. Install Wrangler on a trusted development environment, authenticate with Cloudflare, then run from this directory:

```sh
npx wrangler deploy
```

3. Cloudflare will provide a `workers.dev` HTTPS address. Check its `/health` endpoint.
4. In PARS, set the remote search template to:

```
https://YOUR-WORKER.YOUR-SUBDOMAIN.workers.dev/search?q={query}
```

No PC needs to stay running after deployment. The PC is only used to publish updates.

## Upstream instances

The default list is a starting point, not an uptime guarantee. Public instances are run by independent operators. Their JSON format may be disabled, their engines may be blocked, or they may disappear. The Worker tries the next configured instance when one fails.

The current public instance directory is [searx.space](https://searx.space/). It publishes `https://searx.space/data/instances.json` and is updated periodically. Check that an instance accepts `/search?q=test&format=json` before adding it. Configure additional origins with the `SEARXNG_INSTANCES` variable in `wrangler.toml` or Cloudflare Worker settings. Use HTTPS origins only.

## Free-tier limits and reliability

Cloudflare Workers Free currently has a daily request allowance and a per-invocation CPU limit. Check [Cloudflare's current limits](https://developers.cloudflare.com/workers/platform/limits/) before launch. The Worker can be online independently of your computer, but it cannot guarantee 24/7 search results: upstream community instances can fail or block automated traffic. If all upstreams fail, the API returns HTTP 502 and PARS should continue to offer its offline archive.

## Privacy

Search terms are sent from Cloudflare to one of the configured public SearXNG operators. That operator may forward the query to its selected search engines. The Worker does not persist query logs itself, but Cloudflare and upstream operators may process request metadata under their own policies. Do not submit passwords, private messages, or other sensitive information as search queries.

## API response

```json
{
  "query": "PARS",
  "provider": "SearXNG",
  "instance": "baresearch.org",
  "results": [
    {
      "title": "Example",
      "category": "general",
      "snippet": "A short search result description.",
      "url": "https://example.org/page",
      "source": "duckduckgo"
    }
  ]
}
```

Result links open the original HTTPS websites in the device browser. The gateway does not proxy arbitrary web pages.
