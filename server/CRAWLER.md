# PARS Controlled Web Crawler (0.5 preview)

This is a real, conservative crawler prototype. It fetches HTML from explicitly
allowlisted HTTPS hosts, checks `robots.txt`, follows same-host links only,
extracts readable text, and indexes changed pages into the same SQLite FTS5
database used by the PARS Search Node.

## Independent source groups

Maintain two separate host lists:

- `server/seeds/iranian.txt`: Iranian sources.
- `server/seeds/global.txt`: selected international sources.

Each non-comment line must be an exact hostname, for example `example.org`.
The committed files are intentionally empty templates: no domain is silently
approved or crawled without review. Subdomains are not implicitly included.

Run both groups separately from the repository root:

```bash
python -m server.pars_crawler --seeds server/seeds/iranian.txt --category "منابع ایرانی" --max-pages 20 --max-depth 1 --delay 2
python -m server.pars_crawler --seeds server/seeds/global.txt --category "منابع بین‌المللی" --max-pages 20 --max-depth 1 --delay 2
```

The crawler and search node share `server/data/pars-node.sqlite3` by default.
Crawl history and content hashes are stored separately in
`server/data/crawler-state.sqlite3`. Re-running a crawl skips unchanged pages.

## Safety and operating limits

- HTTPS only; only exact hosts in the selected allowlist are eligible.
- Public IP resolution is checked to reduce SSRF risk; private, loopback,
  link-local, reserved, and non-global destinations are rejected.
- Redirects are disabled. Review a redirect target and add it explicitly to
  the correct allowlist before crawling it.
- `robots.txt` is checked and failures to retrieve it are treated as disallow.
- Same-host links only; no arbitrary search-engine discovery or domain hopping.
- A minimum one-second delay, bounded page count/depth, 1 MB page cap,
  HTML-only content, and request timeouts are enforced.
- The crawler does not bypass login, paywalls, CAPTCHAs, or access controls.
- Review each site's terms, copyright rules, and applicable law before adding it.

The IP check is a defensive baseline, not a complete defense against every
DNS-rebinding or hostile-network scenario. Run the crawler in a restricted
environment and do not expose its control process as a public service.

## Current limitations

This prototype does not yet include a scheduler, sitemap ingestion, robust
article extraction, language detection, canonical-link handling, distributed
workers, or production-grade deduplication. It is not a full-web or "national
internet" index. Its actual coverage is only the reviewed hosts and pages
successfully fetched during a run.

## Tests

```bash
python -m unittest discover -s server/tests -v
```
