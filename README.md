# PARS Search

**PARS Search** is an offline-first Android search companion. It is not a full-web crawler or a replacement for Google. Its purpose is to keep a useful local search archive available when public internet access is slow, restricted, or absent.

## Current release: 0.3.0

- Persian RTL interface with a dark theme.
- Local SQLite database with an FTS4 full-text index.
- Relevance ranking that favors title and category matches.
- Persian/Arabic character normalization (ي/ی, ك/ک), diacritic cleanup, and ZWNJ-aware tokenization.
- Built-in Persian starter knowledge.
- Import UTF-8 text files, then search and read them offline.
- Bookmark, share, and delete imported content.
- Export a complete archive backup as JSON.
- Restore a backup after an explicit replacement confirmation.
- Import additive, versioned offline knowledge packs; exact title/category duplicates are skipped.
- Network-presence indicator that does not confuse a local network with public internet access.
- Configurable web-search URL template opened in the external browser. A local intranet search endpoint can be configured when one is available.

## Offline knowledge pack

A starter pack with 20 original Persian articles is included at:

`offline-packs/persian-foundations.v1.json`

To add it to the app:

1. Download the JSON file from the repository to the phone.
2. Open PARS Search.
3. Choose **بازیابی / بسته دانش** and select the downloaded JSON file.
4. The pack is added to the local archive. Existing title/category duplicates are skipped.

A knowledge pack uses this JSON format:

```json
{
  "format": "pars-search-pack",
  "version": 1,
  "title": "Pack title",
  "documents": [
    {
      "title": "Article title",
      "category": "Category",
      "body": "Article text"
    }
  ]
}
```

## Backup and restore

Use **تهیه پشتیبان** to export the complete local archive, including built-in content and bookmarks. Use **بازیابی / بسته دانش** to select a backup file. The app validates its format and asks for confirmation before replacing the current archive.

**Privacy note:** backups are plain JSON and are not encrypted. Store them in a private location and avoid including sensitive personal information.

## Resilience model

1. **No network:** built-in knowledge, imported text, bookmarks, and search remain available.
2. **Local network only:** configure a reachable internal search URL template; the app opens it in the browser without requiring public-internet validation.
3. **Internet available:** the configured search provider opens in the browser.

The network indicator only detects an active network connection. It cannot prove that a particular search provider is reachable. The app does not download remote pages into its own index yet. Its guaranteed offline scope is the content already stored on the device.

A full-web search engine requires separate crawling, indexing, ranking, hosting, and ongoing operations. Those services are intentionally outside this Android-only milestone.

## Build and verification

GitHub Actions installs JDK 17, Android SDK platform 35, and Gradle 8.9, runs JVM unit tests, builds the Android debug APK, and uploads it as an artifact.

For local builds with Gradle 8.9 installed:

```bash
gradle test
gradle :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Privacy

- Local search and ranking are processed on-device.
- Imported text and archive data are stored in the app's private SQLite database.
- Web searches leave the app through the browser and configured provider, so its privacy policy applies.
- The app does not require an account or app-specific backend.
- Manual backups are not encrypted.

## Next engineering milestones

- Android instrumentation tests for database migrations and restore transactions.
- Offline HTML/article reader and a safe saved-page pipeline.
- Incremental sync with a configurable local-network search service.
- Signed, versioned knowledge packs with optional checksums.
- Backup encryption and recovery-key design.
