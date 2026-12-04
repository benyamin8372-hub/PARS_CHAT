#!/usr/bin/env python3
"""Send a Persian daily Iran/world news digest to one Telegram chat.

Required environment variables:
  TELEGRAM_BOT_TOKEN - token from @BotFather (store as a GitHub Actions secret)
  TELEGRAM_CHAT_ID    - destination chat ID (store as a GitHub Actions secret)
Optional:
  NEWS_PER_SECTION   - maximum items per section (default 5)
"""
from __future__ import annotations

import html
import os
import sys
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from email.utils import parsedate_to_datetime

TELEGRAM_API = "https://api.telegram.org"
GOOGLE_NEWS_RSS = "https://news.google.com/rss/search"
UTC_NOW = datetime.now(timezone.utc)
CUTOFF = UTC_NOW - timedelta(hours=24)
MAX_PER_SECTION = max(1, min(int(os.getenv("NEWS_PER_SECTION", "5")), 15))


def fetch_feed(query: str, language: str, region: str) -> list[dict]:
    params = urllib.parse.urlencode({
        "q": query,
        "hl": language,
        "gl": region,
        "ceid": f"{region}:{language}",
    })
    request = urllib.request.Request(
        f"{GOOGLE_NEWS_RSS}?{params}",
        headers={"User-Agent": "PARS-CHAT-NewsDigest/1.0"},
    )
    with urllib.request.urlopen(request, timeout=25) as response:
        payload = response.read()
    root = ET.fromstring(payload)
    items = []
    for item in root.findall("./channel/item"):
        title = (item.findtext("title") or "").strip()
        link = (item.findtext("link") or "").strip()
        pub_date = item.findtext("pubDate") or ""
        source_node = item.find("source")
        source = (source_node.text or "").strip() if source_node is not None else "منبع"
        try:
            published = parsedate_to_datetime(pub_date)
            if published.tzinfo is None:
                published = published.replace(tzinfo=timezone.utc)
            published = published.astimezone(timezone.utc)
        except (TypeError, ValueError, OverflowError):
            continue
        if not title or not link or published < CUTOFF:
            continue
        items.append({
            "title": title,
            "link": link,
            "source": source,
            "published": published,
        })
    return items


def collect_section(query: str, language: str, region: str) -> list[dict]:
    entries = fetch_feed(query, language, region)
    # Deduplicate by normalized title; newest entry wins.
    unique = {}
    for entry in entries:
        key = " ".join(entry["title"].lower().split())
        if key not in unique or entry["published"] > unique[key]["published"]:
            unique[key] = entry
    return sorted(unique.values(), key=lambda x: x["published"], reverse=True)[:MAX_PER_SECTION]


def build_message() -> str:
    sections = [
        ("🇮🇷 ایران", "ایران OR تهران OR اقتصاد ایران OR سیاست ایران", "fa", "IR"),
        ("🌍 جهان", "world news OR international news", "en-US", "US"),
        ("💻 فناوری", "technology OR artificial intelligence OR cybersecurity", "en-US", "US"),
        ("🔬 علم و سلامت", "science OR medical research OR public health", "en-US", "US"),
        ("📈 اقتصاد", "global economy OR markets OR business", "en-US", "US"),
    ]
    blocks = [
        "🗞 بولتن خبری پارس",
        "بخش‌ها: ایران | جهان | فناوری | علم و سلامت | اقتصاد",
        f"خبرهای منتشرشده در ۲۴ ساعت گذشته | {UTC_NOW.astimezone().strftime('%Y-%m-%d %H:%M UTC')}",
    ]
    total = 0
    for heading, query, language, region in sections:
        blocks.append(f"\n{heading}")
        try:
            entries = collect_section(query, language, region)
        except Exception as exc:
            print(f"Feed error ({region}): {exc}", file=sys.stderr)
            entries = []
        if not entries:
            blocks.append("در این بازه خبری از فید دریافت نشد.")
            continue
        for index, entry in enumerate(entries, 1):
            title = entry["title"]
            source = entry["source"]
            link = entry["link"]
            local_time = entry["published"].astimezone().strftime("%H:%M")
            blocks.append(f"{index}. {title}\n   {source} | {local_time}\n   {link}")
            total += 1
    if total == 0:
        blocks.append("\nفعلاً خبر قابل‌تأییدی از فیدهای انتخاب‌شده دریافت نشد.")
    blocks.append("\nلینک هر خبر به منبع اصلی/صفحه خبر در Google News می‌رود.")
    return "\n".join(blocks)


def send_telegram(text: str) -> None:
    token = os.environ["TELEGRAM_BOT_TOKEN"]
    chat_id = os.environ["TELEGRAM_CHAT_ID"]
    url = f"{TELEGRAM_API}/bot{token}/sendMessage"
    # Telegram message limit is 4096 characters. Keep a safe margin.
    chunks = []
    current = ""
    for line in text.splitlines():
        candidate = f"{current}\n{line}" if current else line
        if len(candidate) > 3900 and current:
            chunks.append(current)
            current = line
        else:
            current = candidate
    if current:
        chunks.append(current)
    for chunk in chunks:
        data = urllib.parse.urlencode({
            "chat_id": chat_id,
            "text": chunk,
            "disable_web_page_preview": "true",
        }).encode()
        request = urllib.request.Request(url, data=data, method="POST")
        try:
            with urllib.request.urlopen(request, timeout=25) as response:
                result = response.read().decode("utf-8")
        except urllib.error.HTTPError as exc:
            # Include Telegram's response body so Actions logs show the exact cause
            # (for example: chat not found, bot blocked, or malformed message).
            details = exc.read().decode("utf-8", errors="replace")
            raise RuntimeError(f"Telegram API HTTP {exc.code}: {details[:1000]}") from exc
        if '"ok":true' not in result:
            raise RuntimeError(f"Telegram API rejected message: {result[:1000]}")


if __name__ == "__main__":
    message = build_message()
    send_telegram(message)
    print("Daily Persian news digest sent.")
