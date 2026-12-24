# PARS Search

**PARS Search** is an offline-first Android search app with an optional Cloudflare-hosted online search gateway and an optional local-network search node. The cloud gateway runs independently of the user's computer and uses public SearXNG instances as upstream search providers.

## Development version: 0.6.0

- Persian RTL Android interface with a dark theme.
- Local SQLite database with an FTS4 full-text index and relevance ranking.
- Persian/Arabic character normalization (ي/ی, ك/ک), diacritic cleanup, and ZWNJ-aware tokenization.
- Built-in Persian starter knowledge and importable offline packs.
- Import UTF-8 text files, search and read them offline.
- Bookmark, share, and delete imported content.
- Complete JSON archive backup and restore, with confirmation before replacing current data.
- Cloud search gateway integration: normalized SearXNG results appear inside the PARS interface; result links open the original HTTPS website.\n- Optional local-network search API client for a trusted LAN node.
- Network-presence indicator that does not confuse a local network with public internet access.
- Separate browser-based web-search fallback.

## Cloud search gateway (0.6 preview)

The Cloudflare Worker in [cloudflare/](cloudflare/) provides a stable HTTPS endpoint without requiring a personal computer or VPS to stay online. It queries public SearXNG community instances, normalizes results, and falls back to another configured instance when one fails.

The Worker is deployed to the connected Cloudflare account at `https://pars-search-gateway.benyamin8372.workers.dev`. The Android app defaults to this endpoint. To redeploy or change settings, follow [cloudflare/README.md](cloudflare/README.md). To set a different endpoint manually, use **تنظیم جست‌وجوی آنلاین PARS** in the app:

```
https://pars-search-gateway.benyamin8372.workers.dev/search?q={query}
```

The free Cloudflare Workers plan has daily request and CPU limits. Public SearXNG instances are independently operated and can disable JSON, block automated traffic, or become unavailable. Therefore the gateway can remain hosted independently of your computer, but online search results are not guaranteed to be available 24/7. The offline archive remains available when the upstream services fail.

Search queries are sent to the selected public SearXNG operator and may be forwarded to the search engines it uses. Do not send sensitive information in search queries. See [cloudflare/README.md](cloudflare/README.md) for deployment, limits, and privacy details.

## Run a local search node

The optional node runs on a computer inside the same trusted network as the Android phone. It indexes the included knowledge pack plus local text, Markdown, and HTML files. It does not crawl arbitrary websites.

From the repository root with Python 3.10+:

```bash
python server/pars_node.py
```

By default it listens only on `127.0.0.1:8765`. To allow a phone on the same trusted Wi-Fi/LAN to reach it:

```bash
python server/pars_node.py --host 0.0.0.0 --port 8765
```

Add local text files under `server/content/` and restart the node to index them. More packs can be supplied with repeated `--pack` arguments.

In PARS Search, choose **تنظیم سرور** and set the local API template to:

```
http://COMPUTER-LAN-IP:8765/search?q={query}
```

For example:

```
http://192.168.1.20:8765/search?q={query}
```

The phone and computer must be on the same LAN. No public internet is required. After searching, tap a result to read its full text inside the app, then choose **ذخیره برای مطالعه آفلاین** to add it to the phone's local archive.

See [server/README.md](server/README.md) for API details and network safety notes.

## Offline knowledge pack

A starter pack with 20 original Persian articles is included at:

`offline-packs/persian-foundations.v1.json`

To add it to the phone, download the JSON file, open PARS Search, choose **بازیابی / بسته دانش**, and select the file. The app adds its content to the local archive and skips exact title/category duplicates.

## Backup and restore

Use **تهیه پشتیبان** to export the complete local archive, including built-in content and bookmarks. Use **بازیابی / بسته دانش** to select a backup file. The app validates its format and asks for confirmation before replacing the current archive.

**Privacy note:** backups are plain JSON and are not encrypted. Store them in a private location and avoid including sensitive personal information.

## Resilience model

1. **No network:** built-in knowledge, imported text, bookmarks, and saved articles remain searchable.
2. **Local network only:** the app queries a reachable PARS Search Node over the private network and displays its results inside the app.
3. **Internet available:** the local node still works; the separate browser-search action can open a configured web provider.

The local node is read-only and has no web crawler or admin endpoint. It indexes only the knowledge packs and files supplied to it. Its HTTP mode is intended for trusted private networks; do not expose it through public port forwarding. The Android client only permits plain HTTP for private/local hosts and requires HTTPS for public hosts.

A full-web search engine requires separate crawling, indexing, ranking, hosting, and ongoing operations. These are future components, not capabilities claimed by this release.

## Build and verification

GitHub Actions runs Python node tests, Node.js Cloudflare Worker tests, Kotlin unit tests, builds the Android debug APK, and uploads a CI artifact.

For local Android builds with Gradle 8.9 installed:

```bash
gradle test
gradle :app:assembleDebug
```

For the Python node tests:

```bash
python -m unittest discover -s server/tests -v
```

## Privacy

- Local archive searches and ranking run on-device.
- The local node receives the query over the configured network.
- On a private HTTP LAN, query traffic is not encrypted. Use a trusted network and avoid sensitive queries.
- Imported text and saved articles are stored in the app's private SQLite database.
- Opening an online result leaves the app through the external browser and the original website.
- The app requires no account and no app-specific cloud backend.
- Manual backups are not encrypted.

## Next engineering milestones

- Android instrumentation tests for FTS4 migrations and restore transactions.
- Signed knowledge packs and encrypted backup export.
- Optional authenticated local-node access for shared or less-trusted networks.
- Incremental indexing and controlled connectors for selected intranet sources.
