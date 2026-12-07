<div dir="rtl">

# راهنمای انتشار روی Modrinth

همه‌ی فایل‌های لازم آماده شده‌اند؛ فقط باید یک توکن بسازید و یک دستور اجرا کنید.

## فایل‌های آماده

| فایل | کاربرد |
|---|---|
| `modrinth/description.md` | متن کامل صفحه‌ی پروژه (انگلیسی + بخش فارسی) |
| `modrinth/hakulib-description.md` | متن صفحه‌ی پروژه‌ی کتابخانه‌ی HakuLib |
| `modrinth/CHANGELOG.md` | تغییرات نسخه‌ی `0.1.0-alpha.1` |
| `modrinth/icon.png` | آیکون پروژه (۵۱۲×۵۱۲) — همان آیکون داخل مود هم هست |
| `scripts/publish-modrinth.sh` | اسکریپت انتشار خودکار (هم پروژه می‌سازد، هم نسخه آپلود می‌کند) |
| `.github/workflows/publish-modrinth.yml` | انتشار خودکار با تگ `v*` روی GitHub Actions |

> 📦 برای انتشار روی CurseForge، راهنمای جداگانه‌ی [`curseforge/PUBLISHING.md`](../curseforge/PUBLISHING.md) را ببینید.

## ۱) ساخت توکن Modrinth

۱. وارد `https://modrinth.com/settings/pats` شوید.
۲. **Create PAT** را بزنید و این دسترسی‌ها را تیک بزنید:
   - `PROJECT_CREATE`
   - `PROJECT_WRITE`
   - `VERSION_CREATE`
   - `VERSION_WRITE`
۳. توکن (`mrp_...`) را کپی کنید. این توکن فقط یک‌بار نمایش داده می‌شود.

## ۲) ساخت بیلد

```bash
./gradlew build
```

## ۳) انتشار (یک دستور)

```bash
MODRINTH_TOKEN=mrp_توکن_شما ./scripts/publish-modrinth.sh
```

اسکریپت به‌صورت خودکار:

- پروژه‌ی **HakuLib** و **Splitscreen LAN** را می‌سازد (اگر از قبل وجود داشته باشند، به‌روزرسانی می‌کند).
- متن توضیحات، آیکون و لینک‌های سورس را تنظیم می‌کند.
- JAR کتابخانه را روی پروژه‌ی HakuLib و JAR اصلی را روی پروژه‌ی Splitscreen LAN آپلود می‌کند.
- وابستگی‌ها را وصل می‌کند: `fabric-api` (اجباری)، `hakulib` (اجباری)، `modmenu` (اختیاری).

پیش‌نیاز اجرای اسکریپت: `bash`، `curl` و `jq`.

### گزینه‌ها

```bash
# نوع نسخه (alpha / beta / release) — پیش‌فرض از روی شماره‌ی نسخه تشخیص داده می‌شود
MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh --version-type beta

# اگر پروژه از قبل ساخته شده و آیدی آن را دارید
MODRINTH_PROJECT_ID=xxxxxxx MODRINTH_HAKULIB_PROJECT_ID=yyyyyyy MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh

# اگر نمی‌خواهید HakuLib آپلود شود
MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh --skip-hakulib
```

## ۴) انتشار خودکار با GitHub Actions

۱. در مخزن: **Settings → Secrets and variables → Actions** و این Secretها را بسازید:
   - `MODRINTH_TOKEN` → همان توکن
   - `MODRINTH_PROJECT_ID` → آیدی پروژه‌ی Splitscreen LAN (از `https://modrinth.com/mod/splitscreen` بعد از ساخت)
   - `MODRINTH_HAKULIB_PROJECT_ID` → آیدی پروژه‌ی HakuLib
۲. یک تگ بزنید:

```bash
git tag v0.1.0-alpha.1
git push origin v0.1.0-alpha.1
```

اگر Secret تنظیم نشده باشد، ورک‌فلو بدون خطا از انتشار رد می‌شود و بیلد دست‌نخورده می‌ماند.

## نکته‌ها

- در `gradle.properties` مقدار `mod_version` نسخه‌ی منتشرشده را تعیین می‌کند.
- نسخه‌ی بازی باید در Modrinth موجود باشد؛ نسخه‌ی هدف `26.3` است. اگر Modrinth هنوز `26.3` را نپذیرفت، در صفحه‌ی پروژه → **Versions → Game versions** آن را اضافه کنید.
- آیکون پروژه در `modrinth/icon.png` است و همان فایل داخل JAR هم قرار دارد (`assets/splitscreen-lan/icon.png`) تا در Mod Menu هم نمایش داده شود.
- لایسنس پروژه **MIT** است و به‌صورت خودکار انتخاب می‌شود.

</div>

<div dir="rtl">

## الگوی نسخه‌گذاری

| نسخه | تگ GitHub | نوع در Modrinth |
|---|---|---|
| `0.1.0a` | `v0.1.0a` | alpha |
| `0.1.0a.1` | `v0.1.0a.1` | alpha |
| `0.1.0a.2` | `v0.1.0a.2` | alpha |
| `0.2.0b` | `v0.2.0b` | beta |

- برای نسخه‌ی جدید فقط یک مقدار را عوض کنید: `mod_version` در `gradle.properties`.
- اسکریپت نوع نسخه (alpha / beta / release) را خودش از روی همین الگو تشخیص می‌دهد.
- تگ GitHub با `v` شروع می‌شود، ولی `version_number` در Modrinth بدون `v` است.

</div>
