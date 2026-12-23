# PARS Search

**PARS Search** is an offline-first Android search companion. It is not a full-web crawler or a replacement for Google. Its first milestone focuses on reliable local search when connectivity is slow, restricted, or absent.

## Current MVP (0.2.0)

- Persian RTL interface with a dark theme.
- Local SQLite database seeded with a small, original Persian knowledge pack.
- Search over titles, categories, and body text with relevance scoring.
- Persian/Arabic character normalization (ي/ی, ك/ک), diacritic cleanup, and ZWNJ-aware tokenization.
- Save/bookmark documents.
- Import plain-text, Markdown, HTML, and JSON text through Android's document picker.
- Read imported content offline; delete imported documents.
- Show a basic network availability indicator.
- Open a configurable web-search URL template in the user's browser.

## Resilience model

1. **No network:** local knowledge and imported documents remain searchable.
2. **Local network only:** locally hosted sources can be used by configuring a reachable web-search URL template, if that service is available on the local network.
3. **Internet available:** the configured search provider opens in the browser.

A network indicator cannot guarantee that a specific search provider is reachable. A real Google-scale search service requires a crawler, servers, indexing infrastructure, and ongoing operations. This Android app deliberately keeps local search independent of those services.

## Build

GitHub Actions installs JDK 17, Android SDK platform 35, and Gradle 8.9, runs unit tests, builds the debug APK, and uploads it as an artifact.

For local builds with Gradle 8.9 installed:

```bash
gradle test
gradle :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Privacy

- Searches against the local archive are processed on-device.
- Imported text is stored in the app's private SQLite database.
- Web searches leave the app through the browser and configured provider, so its privacy policy applies.
- The app does not require an account or app-specific backend.

## Roadmap

- Better indexing for large local collections.
- Downloadable, versioned offline knowledge packs.
- Optional local-network source connectors.
- Safer in-app preview of trusted sources.
- Backup and restore of the local archive.

## Manual smoke test

1. Install the debug APK on Android 7.0 or newer.
2. Start the app in airplane mode and search for "SQLite" and "ایران".
3. Search using Arabic letter variants such as "ك" and "ي"; results should still match Persian forms.
4. Save a result, switch to "نشان‌شده‌ها", and verify it appears there.
5. Import a small UTF-8 text file, enable airplane mode, and search for a word inside it.
6. Open an imported item, share it, and delete it.
7. Configure a reachable local or public search URL template containing `{query}`; web search opens in the external browser when a network is available.

The app does not fetch remote pages into its own index yet. Its guaranteed offline search scope is the built-in knowledge pack plus text files imported by the user.
