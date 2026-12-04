# BENTECH AI — Telegram webhook

نسخه شخصی و فارسی‌زبان BENTECH با Gemini API، محدودیت ۱۰ پیام روزانه و حافظه مکالمه.

## معماری

- Cloudflare Worker: دریافت webhook تلگرام و اتصال به Gemini
- Cloudflare KV: ذخیره تاریخچه مکالمه و شمارنده روزانه
- محدودیت دسترسی: فقط شناسه‌ای که در `TELEGRAM_CHAT_ID` تنظیم شده است
- منطقه زمانی شمارنده: Asia/Tehran
- دستورها: `/start`، `/help`، `/usage` و `/reset`

## راه‌اندازی

این سرویس از GitHub Actions زمان‌بندی‌شده اجرا نمی‌شود؛ برای دریافت پیام زنده باید Worker مستقر و webhook تلگرام ثبت شود.

1. در Cloudflare یک حساب تحت مدیریت والد/سرپرست بسازید و وارد Workers & Pages شوید.
2. یک KV namespace با نام دلخواه مانند `BENTECH_STATE` ایجاد کنید.
3. مقدار شناسه KV را در `wrangler.toml` جایگزین `REPLACE_WITH_YOUR_KV_NAMESPACE_ID` کنید.
4. این پوشه را به‌عنوان Worker مستقر کنید یا با Wrangler از مسیر `telegram_ai_worker` اجرا کنید.
5. این متغیرها را در تنظیمات Worker تعریف کنید:
   - `TELEGRAM_BOT_TOKEN` (Secret)
   - `GEMINI_API_KEY` (Secret)
   - `WEBHOOK_SECRET` (Secret؛ حداقل ۳۲ نویسه تصادفی، فقط حروف انگلیسی و اعداد و زیرخط)
   - `TELEGRAM_CHAT_ID` (Variable؛ شناسه عددی حساب شخصی)
   - `GEMINI_MODEL` (Variable اختیاری؛ پیش‌فرض `gemini-2.5-flash`)
6. آدرس Worker را یادداشت کنید؛ مسیر webhook برابر `/telegram` است.
7. webhook را یک‌بار با Telegram Bot API ثبت کنید و مقدار `secret_token` را دقیقاً برابر `WEBHOOK_SECRET` قرار دهید. توکن ربات را در چت یا مخزن منتشر نکنید.
8. آدرس `/health` را باز کنید؛ باید JSON با `ok: true` برگرداند.
9. در تلگرام به ربات `/start` بفرستید.

## استقرار با Wrangler

نیازمند Node.js و Wrangler است. از مسیر این پوشه:

```bash
npm install --save-dev wrangler
npx wrangler login
npx wrangler deploy
npx wrangler secret put TELEGRAM_BOT_TOKEN
npx wrangler secret put GEMINI_API_KEY
npx wrangler secret put WEBHOOK_SECRET
```

متغیرهای غیرمحرمانه و KV binding را در تنظیمات Worker یا فایل پیکربندی تنظیم کنید.

## نکات

- هیچ‌یک از کلیدها را در سورس، Commit یا پیام تلگرام قرار ندهید.
- این نسخه فقط متن را پردازش می‌کند.
- پیام‌های دستورها جزو سهمیه ۱۰ پیام مکالمه‌ای حساب نمی‌شوند.
- حافظه ۶ پیام آخر (۳ رفت‌وبرگشت) نگه داشته می‌شود.
- Cloudflare KV ذخیره‌سازی eventually consistent است؛ برای استفاده شخصی و تک‌کاربره مناسب است، اما شمارنده در درخواست‌های هم‌زمان تضمین اتمی ندارد.
- سهمیه رایگان Cloudflare و Gemini ممکن است تغییر کند و دسترسی سرویس به کشور/حساب بستگی دارد.
