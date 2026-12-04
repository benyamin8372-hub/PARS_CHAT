# PARS CHAT — چت پارس

پیام‌رسان اندرویدی فارسی با Kotlin و Jetpack Compose؛ هویت بصری آن از هنر ایران باستان الهام گرفته شده است: نشان فروهر و حباب گفتگو، لاجوردی تیره، طلایی محدود و فیروزه‌ای.

> **وضعیت پروژه:** آخرین اجرای ثبت‌شده GitHub Actions در ۱۶ نوامبر ۲۰۲۶ موفق بوده و Artifact آزمایشی APK تولید کرده است. بااین‌حال، آزمون نصب و عملکرد روی دستگاه واقعی هنوز تأیید نشده و پروژه آماده انتشار عمومی نیست.

## مشخصات

| مورد | مقدار |
|---|---|
| نام نمایشی | چت پارس |
| سازنده | بنیامین نوری دفرازی |
| Android applicationId | `com.bentech.parschaatt` |
| Kotlin namespace | `com.bentech.parschat` |
| حداقل Android | 7.0 / API 24 |
| Compile SDK | 35 |
| Target SDK | 34 |
| رابط کاربری | فارسی و راست‌به‌چپ |
| شاخه اصلی | `main` |

## قابلیت‌های موجود در سورس

1. ثبت‌نام و ورود با Firebase Authentication
2. نمایه کاربر و تصویر پروفایل
3. فهرست و جست‌وجوی کاربران
4. گفت‌وگوی خصوصی بلادرنگ با Cloud Firestore
5. وضعیت آنلاین و آفلاین و آخرین بازدید
6. رسید خوانده‌شدن پیام
7. ویرایش و حذف نرم پیام
8. پاسخ و فوروارد متنی
9. ارسال و نمایش تصویر
10. ضبط، ارسال و پخش پیام صوتی
11. ایجاد و مدیریت گروه‌ها
12. اعلان پیام با Firebase Cloud Messaging و Cloud Functions
13. مسدودسازی و رفع مسدودسازی کاربران
14. پنل مدیریت مبتنی بر custom claims و توابع سمت سرور

این فهرست بیانگر کد موجود است، نه تأیید عملکرد نهایی همه قابلیت‌ها.

## ساختار مخزن

```text
.
├── .github/workflows/   # گردش‌کار ساخت APK
├── app/                 # برنامه اندروید
├── backend/             # راهنمای راه‌اندازی Firebase
├── docs/                # طراحی، وضعیت پیاده‌سازی و استقرار
├── functions/           # Firebase Cloud Functions
├── firestore.rules      # قوانین امنیتی Firestore
├── storage.rules        # قوانین امنیتی Storage
├── firebase.json
└── README.md
```

## مستندات

- [سیستم طراحی و هویت بصری](docs/PARS_CHAT_DESIGN_SYSTEM.md)
- [وضعیت پیاده‌سازی و موارد باقی‌مانده](docs/PARS_CHAT_IMPLEMENTATION_STATUS.md)
- [راهنمای استقرار Firebase](docs/FIREBASE_DEPLOYMENT.md)
- [طرح صفحات برنامه](docs/PARS_CHAT_SCREEN_BLUEPRINTS.md)
- [راهنمای راه‌اندازی Firebase در Backend](backend/FIREBASE_SETUP.md)

## ساخت APK با GitHub Actions

گردش‌کار **Build PARS CHAT APK** در حال حاضر دستی است:

1. زبانه **Actions** را باز کنید.
2. گردش‌کار **Build PARS CHAT APK** را انتخاب کنید.
3. **Run workflow** را اجرا کنید.
4. پس از اجرای موفق، Artifact با نام `PARS-CHAT-debug-apk` را دریافت کنید.

Secret موردنیاز: `GOOGLE_SERVICES_JSON`. فایل `google-services.json` نباید Commit شود.

**توجه:** تا زمان اجرای موفق Build و آزمون روی دستگاه، APK را نسخه سالم یا آماده انتشار تلقی نکنید.

## راه‌اندازی Firebase

پروژه موجود Firebase با شناسه `parschat-3f91f` و ثبت فعلی Android استفاده می‌شود. ثبت اپ جدید لازم نیست. قوانین Firestore، Storage و Cloud Functions باید طبق [راهنمای استقرار](docs/FIREBASE_DEPLOYMENT.md) منتشر و آزمایش شوند.

## پیش از انتشار

- [ ] استقرار و آزمون قوانین Firestore و Storage
- [ ] استقرار و آزمون Cloud Functions و اعلان‌ها
- [ ] آزمون با دو حساب عادی و یک حساب مدیر
- [ ] اجرای Firebase Emulator و آزمون قواعد امنیتی
- [ ] ساخت موفق APK و نصب روی دستگاه واقعی
- [ ] بررسی RTL، دسترس‌پذیری، خطاها و چرخه عمر حضور کاربر
- [ ] تکمیل صفحه‌بندی پیام‌ها و پایش عملیاتی

## امنیت

هرگز فایل service-account، کلید خصوصی، توکن یا فایل محرمانه Firebase را Commit نکنید. اطلاعات محرمانه ساخت فقط باید در GitHub Actions Secrets یا محیط امن محلی نگهداری شود. برای گزارش آسیب‌پذیری، [SECURITY.md](SECURITY.md) را ببینید.

## مشارکت

برای پیشنهاد تغییر یا گزارش اشکال، ابتدا [CONTRIBUTING.md](CONTRIBUTING.md) را مطالعه کنید.

---
ساخته‌شده توسط **بنیامین نوری دفرازی**.


## ربات مستقل خلاصه اخبار تلگرام

در کنار اپ اندرویدی، یک ربات مستقل برای ارسال خلاصه روزانه اخبار ایران و جهان اضافه شده است. این ربات بخشی از رابط چت اندروید نیست و با GitHub Actions اجرا می‌شود.

- راهنما: [news_bot/README.md](news_bot/README.md)
- کد ارسال خبر: [news_bot/digest.py](news_bot/digest.py)
- زمان‌بندی روزانه: ساعت ۰۸:۰۰ تهران
- بازه خبر: ۲۴ ساعت اخیر؛ حداکثر ۱۰ خبر ایران و ۱۰ خبر جهان

برای فعال‌سازی، در **Settings → Secrets and variables → Actions** دو Secret با نام‌های `TELEGRAM_BOT_TOKEN` و `TELEGRAM_CHAT_ID` اضافه کنید؛ سپس از تب **Actions** گردش‌کار **PARS CHAT Daily News Digest** را دستی اجرا کنید. توکن ربات را داخل سورس یا README قرار ندهید.
