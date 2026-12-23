#!/usr/bin/env python3
"""PARS Search local-network node.

Indexes local text files and PARS Search knowledge packs, then exposes a small
read-only JSON search API. It does not crawl the public web.
"""
from __future__ import annotations

import argparse
import html.parser
import json
import re
import sqlite3
import threading
import time
from collections import defaultdict, deque
from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlsplit

MAX_FILE_BYTES = 1_500_000
MAX_QUERY_LENGTH = 180
MAX_RESULTS = 50
MAX_DOCUMENTS = 5_000
TOKEN_RE = re.compile(r"[^\w]+", re.UNICODE)
DIACRITICS_RE = re.compile(r"[\u064B-\u065F\u0670]")
TRANSLATION = str.maketrans({"ي": "ی", "ى": "ی", "ك": "ک", "ـ": " "})


def normalize_text(value: str) -> str:
    value = DIACRITICS_RE.sub("", value.translate(TRANSLATION).replace("\u200c", " "))
    return " ".join(value.lower().split())


def tokenize(value: str) -> list[str]:
    return [token for token in TOKEN_RE.split(normalize_text(value)) if len(token) > 1]


class PlainTextExtractor(html.parser.HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.parts: list[str] = []
        self.skip_depth = 0

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        if tag.lower() in {"script", "style", "noscript", "svg"}:
            self.skip_depth += 1

    def handle_endtag(self, tag: str) -> None:
        if tag.lower() in {"script", "style", "noscript", "svg"} and self.skip_depth:
            self.skip_depth -= 1

    def handle_data(self, data: str) -> None:
        if not self.skip_depth and data.strip():
            self.parts.append(data.strip())


class SearchIndex:
    def __init__(self, database_path: Path) -> None:
        database_path.parent.mkdir(parents=True, exist_ok=True)
        self.database_path = database_path
        self.lock = threading.RLock()
        with self.connect() as db:
            db.execute("""
                CREATE TABLE IF NOT EXISTS documents (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    category TEXT NOT NULL,
                    body TEXT NOT NULL,
                    source TEXT NOT NULL,
                    updated_at INTEGER NOT NULL,
                    UNIQUE(source, title, category)
                )
            """)
            db.execute("""
                CREATE VIRTUAL TABLE IF NOT EXISTS documents_fts
                USING fts5(doc_id UNINDEXED, title, category, body)
            """)

    @contextmanager
    def connect(self):
        db = sqlite3.connect(self.database_path, timeout=10)
        db.row_factory = sqlite3.Row
        try:
            yield db
            db.commit()
        except Exception:
            db.rollback()
            raise
        finally:
            db.close()

    def add_document(self, title: str, category: str, body: str, source: str) -> int:
        title = title.strip()[:180]
        category = category.strip()[:80] or "عمومی"
        body = body.strip()
        if not title or not body:
            raise ValueError("title and body are required")
        if len(body.encode("utf-8")) > MAX_FILE_BYTES:
            raise ValueError("document is too large")
        with self.lock, self.connect() as db:
            db.execute("""
                INSERT INTO documents(title, category, body, source, updated_at)
                VALUES(?,?,?,?,?)
                ON CONFLICT(source, title, category) DO UPDATE SET
                    body=excluded.body, updated_at=excluded.updated_at
            """, (title, category, body, source[:500], int(time.time())))
            row = db.execute(
                "SELECT id FROM documents WHERE source=? AND title=? AND category=?",
                (source[:500], title, category),
            ).fetchone()
            doc_id = int(row["id"])
            db.execute("DELETE FROM documents_fts WHERE doc_id=?", (doc_id,))
            db.execute(
                "INSERT INTO documents_fts(doc_id,title,category,body) VALUES(?,?,?,?)",
                (
                    doc_id,
                    normalize_text(title),
                    normalize_text(category),
                    normalize_text(body),
                ),
            )
            return doc_id

    def index_pack(self, pack_path: Path) -> int:
        if pack_path.stat().st_size > 20 * 1024 * 1024:
            raise ValueError(f"knowledge pack too large: {pack_path}")
        raw = pack_path.read_bytes()
        payload = json.loads(raw.decode("utf-8"))
        if payload.get("format") != "pars-search-pack" or payload.get("version") != 1:
            raise ValueError(f"unsupported knowledge pack: {pack_path}")
        documents = payload.get("documents")
        if not isinstance(documents, list) or not 1 <= len(documents) <= MAX_DOCUMENTS:
            raise ValueError(f"invalid document list in: {pack_path}")
        added = 0
        source = f"pack:{pack_path.name}"
        for item in documents:
            if not isinstance(item, dict):
                continue
            self.add_document(
                str(item.get("title", "")),
                str(item.get("category", "عمومی")),
                str(item.get("body", "")),
                source,
            )
            added += 1
        return added

    def index_directory(self, content_dir: Path) -> int:
        if not content_dir.exists():
            return 0
        count = 0
        allowed = {".txt", ".md", ".html", ".htm"}
        for path in sorted(content_dir.rglob("*")):
            if count >= MAX_DOCUMENTS:
                break
            if path.is_symlink() or not path.is_file() or path.suffix.lower() not in allowed:
                continue
            raw = path.read_bytes()
            if len(raw) > MAX_FILE_BYTES:
                continue
            text = raw.decode("utf-8-sig", errors="replace")
            if path.suffix.lower() in {".html", ".htm"}:
                parser = PlainTextExtractor()
                parser.feed(text)
                text = " ".join(parser.parts)
            category = path.parent.name if path.parent != content_dir else "اسناد"
            self.add_document(path.stem, category, text, f"file:{path.relative_to(content_dir)}")
            count += 1
        return count

    def search(self, query: str, limit: int = 20) -> list[dict[str, object]]:
        tokens = tokenize(query)[:8]
        if not tokens:
            return []
        expression = " OR ".join(f'"{token}"' for token in tokens)
        limit = max(1, min(int(limit), MAX_RESULTS))
        with self.lock, self.connect() as db:
            rows = db.execute("""
                SELECT d.id, d.title, d.category, d.source,
                       snippet(documents_fts, 3, '', '', ' … ', 18) AS excerpt,
                       bm25(documents_fts) AS rank
                FROM documents_fts
                JOIN documents d ON d.id = CAST(documents_fts.doc_id AS INTEGER)
                WHERE documents_fts MATCH ?
                ORDER BY rank ASC
                LIMIT ?
            """, (expression, limit)).fetchall()
        return [
            {
                "title": row["title"],
                "category": row["category"],
                "snippet": row["excerpt"] or "",
                "url": f"/document/{row['id']}",
                "source": row["source"],
            }
            for row in rows
        ]

    def get_document(self, document_id: int) -> dict[str, object] | None:
        with self.lock, self.connect() as db:
            row = db.execute(
                "SELECT id,title,category,body,source,updated_at FROM documents WHERE id=?",
                (document_id,),
            ).fetchone()
        if row is None:
            return None
        return dict(row)

    def count(self) -> int:
        with self.connect() as db:
            return int(db.execute("SELECT COUNT(*) FROM documents").fetchone()[0])


class RateLimiter:
    def __init__(self, requests_per_minute: int = 90) -> None:
        self.limit = requests_per_minute
        self.requests: dict[str, deque[float]] = defaultdict(deque)
        self.lock = threading.Lock()

    def allow(self, address: str) -> bool:
        now = time.monotonic()
        with self.lock:
            entries = self.requests[address]
            while entries and now - entries[0] > 60:
                entries.popleft()
            if len(entries) >= self.limit:
                return False
            entries.append(now)
            return True


def make_handler(index: SearchIndex):
    limiter = RateLimiter()

    class Handler(BaseHTTPRequestHandler):
        server_version = "PARS-Search-Node/0.4"

        def send_json(self, status: int, payload: dict[str, object]) -> None:
            data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.end_headers()
            self.wfile.write(data)

        def do_GET(self) -> None:  # noqa: N802
            client_ip = self.client_address[0]
            if not limiter.allow(client_ip):
                self.send_json(429, {"error": "rate limit exceeded"})
                return
            if len(self.path) > 2_048:
                self.send_json(414, {"error": "request URI too long"})
                return

            parsed = urlsplit(self.path)
            params = parse_qs(parsed.query, keep_blank_values=True)

            if parsed.path == "/health":
                self.send_json(200, {
                    "engine": "PARS Search Node",
                    "status": "ok",
                    "documents": index.count(),
                })
                return

            if parsed.path == "/search":
                query = params.get("q", [""])[0].strip()
                if not query or len(query) > MAX_QUERY_LENGTH:
                    self.send_json(400, {"error": "query is empty or too long"})
                    return
                try:
                    limit = int(params.get("limit", ["20"])[0])
                except ValueError:
                    limit = 20
                results = index.search(query, limit)
                self.send_json(200, {
                    "engine": "PARS Search Node",
                    "query": query,
                    "count": len(results),
                    "results": results,
                })
                return

            if parsed.path.startswith("/document/"):
                try:
                    document_id = int(parsed.path.rsplit("/", 1)[1])
                except ValueError:
                    self.send_json(400, {"error": "invalid document id"})
                    return
                document = index.get_document(document_id)
                if document is None:
                    self.send_json(404, {"error": "document not found"})
                else:
                    self.send_json(200, document)
                return

            self.send_json(404, {"error": "not found"})

        def do_POST(self) -> None:  # noqa: N802
            self.send_json(405, {"error": "method not allowed"})

        def log_message(self, fmt: str, *args: object) -> None:
            print(f"[{self.client_address[0]}] {fmt % args}")

    return Handler


def main() -> None:
    root = Path(__file__).resolve().parent.parent
    parser = argparse.ArgumentParser(description="Run the PARS Search local-network node")
    parser.add_argument("--host", default="127.0.0.1", help="Use 0.0.0.0 only on a trusted LAN")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--db", type=Path, default=Path(__file__).resolve().parent / "data" / "pars-node.sqlite3")
    parser.add_argument("--content", type=Path, default=Path(__file__).resolve().parent / "content")
    parser.add_argument(
        "--pack",
        action="append",
        type=Path,
        default=[],
        help="Knowledge pack to index; may be supplied more than once",
    )
    args = parser.parse_args()

    index = SearchIndex(args.db)
    packs = args.pack or [root / "offline-packs" / "persian-foundations.v1.json"]
    for pack_path in packs:
        if pack_path.exists():
            print(f"Indexed {index.index_pack(pack_path)} entries from {pack_path}")
        else:
            print(f"Knowledge pack not found; skipped: {pack_path}")
    print(f"Indexed {index.index_directory(args.content)} text files from {args.content}")
    print(f"Search node ready: http://{args.host}:{args.port}")
    print(f"Documents in index: {index.count()}")
    print("This server is read-only. Expose it only on a trusted private network.")

    server = ThreadingHTTPServer((args.host, args.port), make_handler(index))
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nStopping PARS Search Node.")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
