# Offline knowledge packs

PARS Search accepts JSON packs in version 1 format. The starter pack is `persian-foundations.v1.json`.

A pack must contain:
- `format`: `pars-search-pack`
- `version`: `1`
- `documents`: a non-empty array of objects with `title`, `category`, and `body`

Limits enforced by the app: 20 MB file size, 5,000 documents, 1.5 MB per article, and 18 million total article characters. Imported packs are additive. Exact title/category duplicates are skipped. The app never evaluates scripts or HTML from a pack; article bodies are stored and displayed as text.
