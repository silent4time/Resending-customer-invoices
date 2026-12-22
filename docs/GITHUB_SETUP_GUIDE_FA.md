# راهنمای کامل بارگذاری در گیتهاب و دریافت APK امضاشده

## ۱. فایل‌های ذخیره‌شده در گوگل درایو
- **`Resending-customer-invoices-android-project.zip`**: سورس کامل پروژه اندروید (برای آپلود در گیتهاب — بدون هیچ‌گونه رمز یا کلید خصوصی).
- **`resending-customer-invoices-signing-keys.zip`**: کلید امضای دیجیتال Release (`resending-invoices-release.jks`)، گواهی PEM، فایل `keystore.properties` و مقدار Base64 برای GitHub Secrets.

> **هشدار امنیتی:** فایل `resending-customer-invoices-signing-keys.zip` را هرگز در گیتهاب آپلود نکنید.

## ۲. مراحل آپلود در گیتهاب
1. فایل `Resending-customer-invoices-android-project.zip` را از حالت فشرده خارج کنید.
2. محتوای پوشه را با GitHub Desktop یا `git push` به مخزن زیر منتقل کنید:
   `https://github.com/silent4time/Resending-customer-invoices`
3. وارد `Settings -> Secrets and variables -> Actions` شوید و ۴ مقدار درج‌شده در `SIGNING_KEYS_INFO.txt` را به‌عنوان Repository Secret اضافه کنید.
4. وارد تب `Actions` شوید و ورک‌فلو `Build & Sign Android APK` را اجرا کنید. پس از پایان بیلد، فایل APK امضاشده (v1 + v2) آماده دانلود خواهد بود.
