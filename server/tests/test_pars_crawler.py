from __future__ import annotations

import tempfile
import unittest
from email.message import Message
from pathlib import Path

from server.pars_crawler import (
    ControlledCrawler, load_domains, normalize_url, parse_page, host_is_public
)
from server.pars_node import SearchIndex


class FakeResponse:
    def __init__(self, url, body, content_type):
        self._url = url
        self._body = body.encode("utf-8")
        self.headers = Message()
        self.headers["Content-Type"] = content_type

    def geturl(self):
        return self._url

    def read(self, size=-1):
        return self._body if size < 0 else self._body[:size]

    def close(self):
        pass


class FakeOpener:
    def __init__(self, pages):
        self.pages = pages

    def open(self, request, timeout=0):
        url = request.full_url
        if url not in self.pages:
            raise OSError("not found")
        body, content_type = self.pages[url]
        return FakeResponse(url, body, content_type)


class CrawlerPolicyTests(unittest.TestCase):
    def test_only_https_and_default_port_urls_are_normalized(self):
        self.assertEqual(normalize_url("https://Example.org/a b#fragment"), "https://example.org/a%20b")
        self.assertIsNone(normalize_url("http://example.org/"))
        self.assertIsNone(normalize_url("https://example.org:8443/"))
        self.assertIsNone(normalize_url("https://user:pass@example.org/"))

    def test_allowlist_is_exact_host_not_suffix_match(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "domains.txt"
            path.write_text("# sources\nexample.org\n", encoding="utf-8")
            domains = load_domains(path)
            crawler = ControlledCrawler(
                SearchIndex(Path(temp) / "index.sqlite3"),
                Path(temp) / "state.sqlite3",
                domains, "test", resolver=lambda *a, **k: [(None, None, None, None, ("93.184.216.34", 0))],
                sleeper=lambda _: None,
            )
            self.assertEqual(crawler.allowed_url("https://example.org/"), "https://example.org/")
            self.assertIsNone(crawler.allowed_url("https://sub.example.org/"))

    def test_private_ip_is_rejected(self):
        resolver = lambda *a, **k: [(None, None, None, None, ("127.0.0.1", 0))]
        self.assertFalse(host_is_public("localhost", resolver))

    def test_parser_extracts_text_and_links_without_script_content(self):
        page = parse_page(
            "https://example.org/",
            "<html><title>عنوان آزمایشی</title><script>hidden secret</script>"
            "<p>" + ("متن قابل نمایه‌سازی " * 12) + "</p><a href='/next'>ادامه</a></html>",
        )
        self.assertIsNotNone(page)
        self.assertEqual(page.title, "عنوان آزمایشی")
        self.assertNotIn("hidden secret", page.text)
        self.assertEqual(page.links, ["/next"])

    def test_crawler_indexes_allowed_pages_and_skips_unchanged_content(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            start = "https://example.org/"
            child = "https://example.org/next"
            article = "<title>صفحه نمونه</title><p>" + ("محتوای معتبر برای جست‌وجو " * 8) + "</p>"
            pages = {
                "https://example.org/robots.txt": ("User-agent: *\\nAllow: /\\n", "text/plain"),
                start: (article + '<a href="/next">بعدی</a>', "text/html; charset=utf-8"),
                child: (article.replace("صفحه نمونه", "صفحه دوم"), "text/html; charset=utf-8"),
            }
            index = SearchIndex(root / "index.sqlite3")
            crawler = ControlledCrawler(
                index, root / "state.sqlite3", {"example.org"}, "آزمایشی",
                max_pages=5, max_depth=1, resolver=lambda *a, **k: [
                    (None, None, None, None, ("93.184.216.34", 0))
                ],
                opener=FakeOpener(pages), sleeper=lambda _: None,
            )
            first = crawler.crawl([start])
            self.assertEqual(first["indexed"], 2)
            self.assertEqual(index.count(), 2)
            second = crawler.crawl([start])
            self.assertEqual(second["indexed"], 0)
            self.assertEqual(index.count(), 2)

    def test_seed_loader_rejects_malformed_entries(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "bad.txt"
            path.write_text("https://example.org/path\n", encoding="utf-8")
            with self.assertRaises(ValueError):
                load_domains(path)


if __name__ == "__main__":
    unittest.main()
