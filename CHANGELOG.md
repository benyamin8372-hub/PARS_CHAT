# Changelog

## 0.4.0

- Added a Python local-network search node using SQLite FTS5.
- Added read-only JSON endpoints for health, search, and full document retrieval.
- The node indexes the included Persian knowledge pack plus local TXT, Markdown, and HTML files.
- Added per-IP request-rate limiting, query/result bounds, and no-store API responses.
- Added a native Android JSON API client with bounded responses, timeouts, HTTP-private-host restrictions, and same-origin result validation.
- Added in-app remote result cards and full article reading.
- Added saving remote articles into the phone's offline SQLite archive.
- Added local-node configuration to the Android app.
- Added Python unit and HTTP API tests to CI.

## 0.3.0

- Replaced broad SQL substring scans with a SQLite FTS4 full-text index.
- Added a database migration that builds the FTS index for existing 0.2.x data.
- Added complete JSON archive backup and validated restore.
- Added explicit confirmation before replacing the current archive during restore.
- Added additive, versioned offline knowledge-pack import.
- Added a 20-article original Persian foundations pack.
- Added bounded file reads and archive-size/document-count limits.
- Changed network status to detect an active network without claiming public internet access.

### Known limits

- The local node is not a web crawler and does not index the public web automatically.
- The local node has no authentication; expose it only on a trusted private network.
- HTTP traffic on a private LAN is not encrypted.
- Manual Android backups are plain JSON and are not encrypted.
- Android database migration and restore still need on-device instrumentation tests before a public release.
