import os
import sys
import time
import random
from datetime import datetime, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

import requests

TG_TOKEN = os.environ["TELEGRAM_BOT_TOKEN"]
ARCHIVE_ID = os.environ["TELEGRAM_ARCHIVE_CHAT_ID"]
SUPABASE_URL = os.environ["SUPABASE_URL"].rstrip("/")
SUPABASE_KEY = os.environ["SUPABASE_SERVICE_ROLE_KEY"]
ADMIN_IDS = {int(x.strip()) for x in os.getenv("ADMIN_IDS", "").split(",") if x.strip()}
TG = f"https://api.telegram.org/bot{TG_TOKEN}"
DB = f"{SUPABASE_URL}/rest/v1"
HTTP = requests.Session()
HTTP.headers.update({
    "apikey": SUPABASE_KEY,
    "Authorization": f"Bearer {SUPABASE_KEY}",
    "Content-Type": "application/json",
})

def db_get(table, params):
    r = HTTP.get(f"{DB}/{table}", params=params, timeout=25)
    r.raise_for_status()
    return r.json()

def db_upsert(table, payload):
    r = HTTP.post(
        f"{DB}/{table}",
        params={"on_conflict": "telegram_id" if table == "users" else "key" if table == "bot_state" else "file_id"},
        headers={"Prefer": "resolution=merge-duplicates,return=representation"},
        json=payload,
        timeout=25,
    )
    r.raise_for_status()
    return r.json()

def db_insert(table, payload):
    r = HTTP.post(f"{DB}/{table}", headers={"Prefer": "return=representation"}, json=payload, timeout=25)
    r.raise_for_status()
    return r.json()

def db_patch(table, params, payload):
    r = HTTP.patch(f"{DB}/{table}", params=params, json=payload, timeout=25)
    r.raise_for_status()
    return r.json()

def tg(method, payload=None):
    r = HTTP.post(f"{TG}/{method}", json=payload or {}, timeout=40)
    r.raise_for_status()
    data = r.json()
    if not data.get("ok"):
        raise RuntimeError(data.get("description", "Telegram API error"))
    return data["result"]

def send_text(chat_id, text, keyboard=True):
    markup = None
    if keyboard:
        markup = {"inline_keyboard": [
            [{"text": "🎬 ویدیوی انگیزشی جدید", "callback_data": "next"}],
            [{"text": "🔔 فعال‌سازی ارسال روزانه", "callback_data": "daily"},
             {"text": "⏹ توقف روزانه", "callback_data": "stop"}],
        ]}
    return tg("sendMessage", {"chat_id": chat_id, "text": text, "reply_markup": markup} if markup else {"chat_id": chat_id, "text": text})

def register_user(user):
    db_upsert("users", {
        "telegram_id": user["id"],
        "first_name": user.get("first_name", ""),
        "username": user.get("username", ""),
    })

def choose_video(user_id):
    videos = db_get("videos", {"select": "id,file_id,caption", "active": "eq.true", "limit": "1000", "order": "id.asc"})
    if not videos:
        return None
    history = db_get("user_video_history", {"select": "video_id", "telegram_id": f"eq.{user_id}", "limit": "5000"})
    seen = {int(x["video_id"]) for x in history}
    fresh = [v for v in videos if int(v["id"]) not in seen]
    return random.choice(fresh or videos)

def deliver(user_id):
    video = choose_video(user_id)
    if not video:
        send_text(user_id, "هنوز ویدیویی در آرشیو ثبت نشده است. کمی بعد دوباره امتحان کن.")
        return False
    caption = (video.get("caption") or "🎯 هر روز یک قدم به هدفت نزدیک‌تر شو.")[:900]
    tg("sendVideo", {"chat_id": user_id, "video": video["file_id"], "caption": caption})
    try:
        db_insert("user_video_history", {"telegram_id": user_id, "video_id": video["id"]})
    except requests.HTTPError:
        pass
    return True

def handle_message(message):
    user = message.get("from", {})
    if not user or message.get("chat", {}).get("type") != "private":
        return
    uid = int(user["id"])
    register_user(user)
    text = (message.get("text") or "").strip()

    if message.get("video") or (message.get("document") and (message["document"].get("mime_type") or "").startswith("video/")):
        if uid not in ADMIN_IDS:
            send_text(uid, "افزودن ویدیو فقط برای مدیر ربات فعال است.")
            return
        media = message.get("video") or message.get("document")
        copied = tg("copyMessage", {
            "chat_id": ARCHIVE_ID,
            "from_chat_id": message["chat"]["id"],
            "message_id": message["message_id"],
        })
        db_upsert("videos", {
            "file_id": media["file_id"],
            "archive_message_id": copied["message_id"],
            "caption": message.get("caption") or "🎯 ویدیوی انگیزشی",
            "source_note": "admin-upload",
            "active": True,
        })
        send_text(uid, "✅ ویدیو در کانال خصوصی آرشیو شد و به مجموعه اضافه شد.")
        return

    if text.startswith("/myid"):
        send_text(uid, f"شناسه عددی تلگرام شما: `{uid}`", keyboard=False)
    elif text.startswith("/start"):
        send_text(uid, "به ربات ویدیوهای انگیزشی خوش آمدی.\nبرای دریافت ویدیو دکمه زیر را بزن.\n\nبرای ارسال روزانه:\n/daily 5 09:00 Asia/Tehran")
    elif text.startswith("/help"):
        send_text(uid, "دستورها:\n/daily 5 09:00 Asia/Tehran — روزانه ۵ ویدیو در ساعت ۹\n/off — توقف ارسال روزانه\n\nمدیر می‌تواند ویدیوهای مجاز برای بازنشر را در گفت‌وگوی خصوصی برای ربات بفرستد.")
    elif text.startswith("/daily"):
        parts = text.split()
        try:
            count = int(parts[1])
            daily_time = parts[2]
            tz_name = parts[3] if len(parts) > 3 else "Asia/Tehran"
            if not 1 <= count <= 30 or len(daily_time.split(":")) != 2:
                raise ValueError()
            hour, minute = map(int, daily_time.split(":"))
            if not (0 <= hour <= 23 and 0 <= minute <= 59):
                raise ValueError()
            ZoneInfo(tz_name)
            db_patch("users", {"telegram_id": f"eq.{uid}"}, {
                "enabled": True, "daily_count": count,
                "daily_time": f"{hour:02d}:{minute:02d}", "timezone": tz_name,
            })
            send_text(uid, f"✅ ارسال روزانه فعال شد.\nتعداد: {count} ویدیو\nساعت: {daily_time}\nمنطقه زمانی: {tz_name}")
        except (ValueError, IndexError, ZoneInfoNotFoundError):
            send_text(uid, "فرمت درست:\n/daily 5 09:00 Asia/Tehran\nتعداد باید بین ۱ تا ۳۰ باشد.")
    elif text.startswith("/off"):
        db_patch("users", {"telegram_id": f"eq.{uid}"}, {"enabled": False})
        send_text(uid, "ارسال روزانه متوقف شد.")
    else:
        send_text(uid, "از دکمه‌های زیر استفاده کن یا /help را بزن.")

def handle_update(update):
    if update.get("message"):
        handle_message(update["message"])
    elif update.get("callback_query"):
        q = update["callback_query"]
        user = q.get("from", {})
        uid = int(user["id"])
        register_user(user)
        tg("answerCallbackQuery", {"callback_query_id": q["id"]})
        if q.get("data") == "next":
            deliver(uid)
        elif q.get("data") == "daily":
            send_text(uid, "برای نمونه، این دستور را بفرست:\n/daily 5 09:00 Asia/Tehran")
        elif q.get("data") == "stop":
            db_patch("users", {"telegram_id": f"eq.{uid}"}, {"enabled": False})
            send_text(uid, "ارسال روزانه متوقف شد.")

def poll():
    state = db_get("bot_state", {"select": "value", "key": "eq.update_offset", "limit": "1"})
    offset = int(state[0]["value"]) if state else 0
    deadline = time.time() + 210
    while time.time() < deadline:
        try:
            updates = tg("getUpdates", {"offset": offset, "timeout": 20, "allowed_updates": ["message", "callback_query"]})
            for update in updates:
                offset = max(offset, int(update["update_id"]) + 1)
                try:
                    handle_update(update)
                except Exception as exc:
                    print(f"Update processing error: {exc}", flush=True)
                db_upsert("bot_state", {"key": "update_offset", "value": str(offset)})
        except Exception as exc:
            print(f"Polling error: {exc}", flush=True)
            time.sleep(5)

def daily():
    users = db_get("users", {"select": "telegram_id,daily_count,daily_time,timezone,last_sent_date", "enabled": "eq.true", "limit": "10000"})
    now_utc = datetime.now(timezone.utc)
    for user in users:
        try:
            local = now_utc.astimezone(ZoneInfo(user["timezone"]))
            today = local.date().isoformat()
            if local.strftime("%H:%M") < user["daily_time"] or user.get("last_sent_date") == today:
                continue
            uid = int(user["telegram_id"])
            count = max(1, min(30, int(user["daily_count"])))
            sent = 0
            for _ in range(count):
                if not deliver(uid):
                    break
                sent += 1
                time.sleep(0.5)
            db_patch("users", {"telegram_id": f"eq.{uid}"}, {"last_sent_date": today})
            print(f"Daily delivery {uid}: {sent}/{count}", flush=True)
        except Exception as exc:
            print(f"Daily delivery error for {user.get('telegram_id')}: {exc}", flush=True)

if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "poll"
    if mode == "poll":
        poll()
    elif mode == "daily":
        daily()
    else:
        raise SystemExit("Usage: python bot.py [poll|daily]")
