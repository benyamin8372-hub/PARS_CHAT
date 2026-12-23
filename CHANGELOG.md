# Changelog

## 0.3.0

- Replaced broad SQL substring scans with a SQLite FTS4 full-text index.
- Added a database migration that builds the FTS index for existing 0.2.x data.
- Quoted user search tokens in FTS expressions.
- Added complete JSON archive export and validated restore.
- Added explicit confirmation before replacing the current archive during restore.
- Added additive knowledge-pack import with duplicate skipping.
- Added a 20-article original Persian foundations pack.
- Added bounded streaming file reads and archive-size/document-count limits.
- Changed network status to detect an active network without claiming public internet access.
- Allowed the configured web endpoint to open on local-only networks.
- Added tests for Persian/Arabic letter normalization, diacritics, punctuation, and English tokens.

### Known limits

- The app still does not crawl or index arbitrary websites.
- Web search opens a configured provider in the browser; it is not yet rendered as native in-app result cards.
- Manual JSON backups are not encrypted.
- FTS4 migration and restore should receive on-device instrumentation tests before a public release.
