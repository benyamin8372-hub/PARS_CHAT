#!/usr/bin/env python3
"""Controlled, allowlist-only web crawler for PARS Search.

The crawler never discovers arbitrary domains: every host must be present in
one of the operator-maintained seed lists. It is intentionally conservative.
"""
from __future__ import annotations

import argparse
import hashlib
import ipaddress
import json
import re
import socket
import sqlite3
import time
import urllib.error
import urllib.parse
import urllib.robotparser
import urllib.request
from collections import deque
from dataclasses import dataclass
from html.parser import HTMLParser
from pathlib import Path
from typing import Callable

from server.pars_node import SearchIndex

USER_AGENT = "PARSBot/0.5 (+controlled educational search crawler)"
MAX_URL_LENGTH = 2_000
MAX_PAGE_BYTES = 1_000_000
MAX_TEXT_CHARS = 100_000
ALLOWED_TYPES = {"text/html", "application/xhtml+xml"}


def normalize_url(value: str) -> str | None:
    try:
        parts = urllib.parse.urlsplit(value.strip())
        if parts.scheme.lower() != "https" or not parts.hostname:
            return None
        if parts.username or parts.password:
            return None
        host = parts.hostname.lower().rstrip(".")
        if not host or len(value) > MAX_URL_LENGTH:
            return None
        port = parts.port
        if port not in (None, 443):
            return None
        path = parts.path or "/"
        path = urllib.parse.quote(urllib.parse.unquote(path), safe="/%:@!$&'()*+,;=-._~")
        query = parts.query
        return urllib.parse.urlunsplit(("https", host, path, query, ""))
    except (ValueError, UnicodeError):
        return None


def load_domains(path: Path) -> set[str]:
    domains: set[str] = set()
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].strip().lower().rstrip(".")
        if not line:
            continue
        if "/" in line or ":" in line or " " in line or not re.fullmatch(r"[a-z0-9.-]+", line):
            raise ValueError(f"invalid hostname in {path}: {line}")
        if line.startswith(".") or ".." in line:
            raise ValueError(f"invalid hostname in {path}: {line}")
        domains.add(line)
    return domains


def host_is_public(host: str, resolver: Callable = socket.getaddrinfo) -> bool:
    try:
        addresses = resolver(host, None, type=socket.SOCK_STREAM)
    except OSError:
        return False
    if not addresses:
        return False
    for item in addresses:
        try:
            address = ipaddress.ip_address(item[4][0])
        except (ValueError, IndexError, TypeError):
            return False
        if not address.is_global:
            return False
    return True


class PageParser(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.title_parts: list[str] = []
        self.text_parts: list[str] = []
        self.links: list[str] = []
        self.in_title = False
        self.skip_depth = 0

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        values = dict(attrs)
        tag = tag.lower()
        if tag == "title":
            self.in_title = True
        if tag in {"script", "style", "noscript", "svg", "template"}:
            self.skip_depth += 1
        if tag == "a" and values.get("href"):
            self.links.append(values["href"] or "")

    def handle_endtag(self, tag: str) -> None:
        tag = tag.lower()
        if tag == "title":
            self.in_title = False
        if tag in {"script", "style", "noscript", "svg", "template"} and self.skip_depth:
            self.skip_depth -= 1

    def handle_data(self, data: str) -> None:
        value = " ".join(data.split())
        if not value:
            return
        if self.in_title:
            self.title_parts.append(value)
        if not self.skip_depth:
            self.text_parts.append(value)


@dataclass
class Page:
    url: str
    title: str
    text: str
    links: list[str]
    content_hash: str


def parse_page(url: str, html: str) -> Page | None:
    parser = PageParser()
    parser.feed(html)
    title = " ".join(parser.title_parts).strip()[:180] or urllib.parse.urlsplit(url).hostname or url
    body = " ".join(parser.text_parts)
    body = re.sub(r"\s+", " ", body).strip()[:MAX_TEXT_CHARS]
    if len(body) < 80:
        return None
    digest = hashlib.sha256((title + "\n" + body).encode("utf-8")).hexdigest()
    return Page(url, title, body, parser.links, digest)


class SafeRedirectHandler(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        # Redirects are deliberately disabled. The target must be reviewed and
        # added to the relevant allowlist before it can be crawled.
        return None


class ControlledCrawler:
    def __init__(
        self,
        index: SearchIndex,
        state_db: Path,
        domains: set[str],
        category: str,
        delay: float = 2.0,
        max_pages: int = 100,
        max_depth: int = 2,
        timeout: float = 12.0,
        resolver: Callable = socket.getaddrinfo,
        opener=None,
        sleeper: Callable = time.sleep,
    ) -> None:
        if not domains:
            raise ValueError("the domain allowlist is empty")
        self.index = index
        self.domains = domains
        self.category = category
        self.delay = max(1.0, delay)
        self.max_pages = max(1, min(max_pages, 500))
        self.max_depth = max(0, min(max_depth, 5))
        self.timeout = max(3.0, min(timeout, 30.0))
        self.resolver = resolver
        self.opener = opener or urllib.request.build_opener(SafeRedirectHandler)
        self.sleeper = sleeper
        state_db.parent.mkdir(parents=True, exist_ok=True)
        self.state_db = state_db
        with sqlite3.connect(state_db) as db:
            db.execute("""
                CREATE TABLE IF NOT EXISTS crawl_state (
                    url TEXT PRIMARY KEY,
                    content_hash TEXT NOT NULL,
                    crawled_at INTEGER NOT NULL,
                    status TEXT NOT NULL
                )
            """)
        self.robots: dict[str, urllib.robotparser.RobotFileParser] = {}
        self.last_request = 0.0

    def allowed_url(self, url: str) -> str | None:
        normalized = normalize_url(url)
        if not normalized:
            return None
        host = urllib.parse.urlsplit(normalized).hostname or ""
        if host not in self.domains:
            return None
        if not host_is_public(host, self.resolver):
            return None
        return normalized

    def _request(self, url: str, max_bytes: int, allowed_types: set[str] = ALLOWED_TYPES) -> tuple[bytes, str] | None:
        now = time.monotonic()
        wait = self.delay - (now - self.last_request)
        if wait > 0:
            self.sleeper(wait)
        request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT, "Accept": "text/html"})
        self.last_request = time.monotonic()
        try:
            response = self.opener.open(request, timeout=self.timeout)
        except (OSError, urllib.error.URLError, ValueError):
            return None
        try:
            final_url = response.geturl()
            if normalize_url(final_url) != url:
                return None
            content_type = response.headers.get_content_type().lower()
            if content_type not in allowed_types:
                return None
            raw = response.read(max_bytes + 1)
            if len(raw) > max_bytes:
                return None
            charset = response.headers.get_content_charset() or "utf-8"
            return raw, charset
        finally:
            response.close()

    def _robots_allowed(self, url: str) -> bool:
        parts = urllib.parse.urlsplit(url)
        origin = f"{parts.scheme}://{parts.netloc}"
        if origin not in self.robots:
            robots_url = origin + "/robots.txt"
            parser = urllib.robotparser.RobotFileParser()
            parser.set_url(robots_url)
            fetched = self._request(robots_url, 128_000, ALLOWED_TYPES | {"text/plain"})
            if fetched is None:
                # Fail closed when robots.txt cannot be retrieved.
                return False
            raw, charset = fetched
            try:
                parser.parse(raw.decode(charset, errors="replace").splitlines())
            except LookupError:
                parser.parse(raw.decode("utf-8", errors="replace").splitlines())
            self.robots[origin] = parser
        return self.robots[origin].can_fetch(USER_AGENT, url)

    def crawl(self, seeds: list[str]) -> dict[str, int]:
        queue = deque((seed, 0) for seed in seeds)
        queued: set[str] = set()
        visited: set[str] = set()
        indexed = skipped = failed = 0
        while queue and len(visited) < self.max_pages:
            raw_url, depth = queue.popleft()
            url = self.allowed_url(raw_url)
            if not url or url in queued or url in visited:
                skipped += 1
                continue
            queued.add(url)
            if depth > self.max_depth:
                skipped += 1
                continue
            visited.add(url)
            if not self._robots_allowed(url):
                skipped += 1
                continue
            fetched = self._request(url, MAX_PAGE_BYTES)
            if fetched is None:
                failed += 1
                continue
            raw, charset = fetched
            try:
                html = raw.decode(charset, errors="replace")
            except LookupError:
                html = raw.decode("utf-8", errors="replace")
            page = parse_page(url, html)
            if page is None:
                skipped += 1
                continue
            with sqlite3.connect(self.state_db) as db:
                row = db.execute("SELECT content_hash FROM crawl_state WHERE url=?", (url,)).fetchone()
            if row and row[0] == page.content_hash:
                skipped += 1
            else:
                self.index.add_document(page.title, self.category, page.text, url)
                with sqlite3.connect(self.state_db) as db:
                    db.execute(
                        "INSERT INTO crawl_state(url,content_hash,crawled_at,status) VALUES(?,?,?,?) "
                        "ON CONFLICT(url) DO UPDATE SET content_hash=excluded.content_hash,"
                        "crawled_at=excluded.crawled_at,status=excluded.status",
                        (url, page.content_hash, int(time.time()), "indexed"),
                    )
                indexed += 1
            if depth < self.max_depth:
                for href in page.links:
                    target = urllib.parse.urljoin(url, href)
                    target = self.allowed_url(target)
                    if target and target not in queued and target not in visited:
                        queue.append((target, depth + 1))
        return {"visited": len(visited), "indexed": indexed, "skipped": skipped, "failed": failed}


def main() -> None:
    root = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description="Run an allowlist-only PARS web crawler")
    parser.add_argument("--seeds", type=Path, action="append", required=True,
                        help="Domain allowlist file; repeat for independent source groups")
    parser.add_argument("--category", default="وب")
    parser.add_argument("--db", type=Path, default=root / "data" / "pars-node.sqlite3")
    parser.add_argument("--state-db", type=Path, default=root / "data" / "crawler-state.sqlite3")
    parser.add_argument("--max-pages", type=int, default=20)
    parser.add_argument("--max-depth", type=int, default=1)
    parser.add_argument("--delay", type=float, default=2.0)
    args = parser.parse_args()

    index = SearchIndex(args.db)
    totals = {"visited": 0, "indexed": 0, "skipped": 0, "failed": 0}
    for seed_file in args.seeds:
        domains = load_domains(seed_file)
        if not domains:
            print(f"Empty allowlist, skipped: {seed_file}")
            continue
        seeds = [f"https://{domain}/" for domain in sorted(domains)]
        crawler = ControlledCrawler(
            index, args.state_db, domains, args.category,
            delay=args.delay, max_pages=args.max_pages, max_depth=args.max_depth,
        )
        result = crawler.crawl(seeds)
        print(f"{seed_file}: {json.dumps(result, ensure_ascii=False)}")
        for key in totals:
            totals[key] += result[key]
    print(f"Totals: {json.dumps(totals, ensure_ascii=False)}")
    print("Crawl scope is restricted to the supplied exact-host allowlists.")


if __name__ == "__main__":
    main()
