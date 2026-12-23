from __future__ import annotations

import json
import tempfile
import threading
import unittest
from http.server import ThreadingHTTPServer
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import urlopen
from urllib.parse import quote

from server.pars_node import SearchIndex, make_handler, normalize_text, tokenize


class SearchIndexTests(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.index = SearchIndex(self.root / "index.sqlite3")

    def tearDown(self) -> None:
        self.temp.cleanup()

    def test_persian_arabic_normalization(self) -> None:
        self.assertEqual(normalize_text("كِتاب ي"), normalize_text("کتاب ی"))
        self.assertEqual(tokenize("شبکه‌داخلی"), ["شبکه", "داخلی"])

    def test_search_returns_ranked_document_and_detail(self) -> None:
        doc_id = self.index.add_document(
            "شبکه داخلی",
            "شبکه",
            "این سند درباره جست‌وجو در شبکه داخلی و سرویس‌های محلی است.",
            "test:local",
        )
        results = self.index.search("شبکه داخلی")
        self.assertTrue(results)
        self.assertEqual(results[0]["title"], "شبکه داخلی")
        self.assertEqual(results[0]["url"], f"/document/{doc_id}")
        detail = self.index.get_document(doc_id)
        self.assertIsNotNone(detail)
        self.assertIn("سرویس‌های محلی", detail["body"])

    def test_pack_import_is_repeatable_without_duplicate_rows(self) -> None:
        pack_path = self.root / "sample.json"
        pack_path.write_text(json.dumps({
            "format": "pars-search-pack",
            "version": 1,
            "documents": [
                {"title": "عنوان آزمایشی", "category": "آزمایش", "body": "متن آزمایشی برای جست‌وجو"}
            ],
        }, ensure_ascii=False), encoding="utf-8")
        self.assertEqual(self.index.index_pack(pack_path), 1)
        self.assertEqual(self.index.index_pack(pack_path), 1)
        self.assertEqual(self.index.count(), 1)
        self.assertEqual(len(self.index.search("متن آزمایشی")), 1)

    def test_rejects_unknown_pack_format(self) -> None:
        pack_path = self.root / "bad.json"
        pack_path.write_text('{"format":"other","version":1,"documents":[]}', encoding="utf-8")
        with self.assertRaises(ValueError):
            self.index.index_pack(pack_path)

    def test_local_directory_indexes_text_and_strips_script_from_html(self) -> None:
        content = self.root / "content"
        content.mkdir()
        (content / "notes.md").write_text("یادداشت درباره SQLite و جست‌وجوی متن", encoding="utf-8")
        (content / "page.html").write_text(
            "<html><title>صفحه</title><script>leakSecret()</script><p>محتوای قابل جست‌وجو</p></html>",
            encoding="utf-8",
        )
        self.assertEqual(self.index.index_directory(content), 2)
        self.assertTrue(self.index.search("SQLite"))
        html_results = self.index.search("قابل جست‌وجو")
        self.assertTrue(html_results)
        self.assertNotIn("leakSecret", html_results[0]["snippet"])


class HttpApiTests(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        index = SearchIndex(Path(self.temp.name) / "index.sqlite3")
        index.add_document("جست‌وجوی محلی", "شبکه", "پاسخ آزمایشی API", "test:api")
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(index))
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.base = f"http://127.0.0.1:{self.server.server_port}"

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)
        self.temp.cleanup()

    def test_health_and_search_endpoints(self) -> None:
        with urlopen(self.base + "/health", timeout=3) as response:
            health = json.loads(response.read().decode("utf-8"))
        self.assertEqual(health["status"], "ok")
        self.assertEqual(health["documents"], 1)

        with urlopen(self.base + "/search?q=" + quote("جست‌وجوی"), timeout=3) as response:
            result = json.loads(response.read().decode("utf-8"))
        self.assertEqual(result["count"], 1)
        self.assertEqual(result["results"][0]["title"], "جست‌وجوی محلی")

    def test_unknown_route_returns_json_404(self) -> None:
        with self.assertRaises(HTTPError) as error:
            urlopen(self.base + "/missing", timeout=3)
        self.assertEqual(error.exception.code, 404)
        payload = json.loads(error.exception.read().decode("utf-8"))
        self.assertEqual(payload["error"], "not found")


if __name__ == "__main__":
    unittest.main()
