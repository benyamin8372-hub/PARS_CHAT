# Changelog

## 0.5.0-preview

- Added an allowlist-only HTTPS crawler with independent Iranian and international host lists.
- Added robots.txt checks, exact-host scope, same-host link traversal, request pacing, depth/page/size limits, and redirect rejection.
- Added HTML text extraction and content-hash based incremental crawl skipping.
- Added crawler policy and extraction tests.
- No default domains are pre-approved; seed lists are empty templates pending review.
