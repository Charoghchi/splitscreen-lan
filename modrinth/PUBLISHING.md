<div dir="rtl">

# راهنمای انتشار روی Modrinth

همه‌ی فایل‌های لازم آماده شده‌اند؛ فقط باید یک توکن بسازید و یک دستور اجرا کنید.

## فایل‌های آماده

| فایل | کاربرد |
|---|---|
| `modrinth/description.md` | متن کامل صفحه‌ی پروژه (انگلیسی + بخش فارسی) |
| `modrinth/hakulib-description.md` | متن صفحه‌ی پروژه‌ی کتابخانه‌ی HakuLib |
| `modrinth/CHANGELOG.md` | متن تغییرات هر نسخه (هم روی Modrinth، هم Release گیت‌هاب) |
| `modrinth/icon.png` | آیکون پروژه (۵۱۲×۵۱۲) — همان آیکون داخل مود هم هست |
| `scripts/publish-modrinth.sh` | اسکریپت انتشار خودکار (هم پروژه می‌سازد، هم نسخه آپلود می‌کند) |
| `.github/workflows/publish-modrinth.yml` | انتشار **دستی** از تب Actions (با تگ هیچ‌چیز آپلود نمی‌شود) |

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

### انتشار همه‌ی نسخه‌های ماینکرفت با یک دستور

برای هر نسخه‌ی ماینکرفت یک JAR جدا ساخته می‌شود (`...-0.2.0a+mc26.2.jar`). اگر همه را در یک پوشه
بگذارید، اسکریپت برای هر کدام یک **نسخه‌ی جدا** روی Modrinth می‌سازد:

```bash
./scripts/publish-modrinth.sh --from-dir dist
```

قواعد نام‌گذاری (خودکار):

| JAR | `version_number` در Modrinth | `game_versions` |
|---|---|---|
| `...+mc26.3.jar` | `0.2.0a` | `26.3` |
| `...+mc26.2.jar` | `0.2.0a+mc26.2` | `26.2` |
| `...+mc26.1.2.jar` | `0.2.0a+mc26.1.2` | `26.1`، `26.1.1`، `26.1.2` |

- نسخه‌ای که با `minecraft_version` در `gradle.properties` یکی است شماره‌ی تمیز (`0.2.0a`) می‌گیرد؛
  بقیه `+mc<نسخه>` می‌گیرند تا شماره‌ها تکراری نشوند.
- JAR ساخته‌شده برای `26.1.2` خودکار به همه‌ی نسخه‌های `26.1.x` ثبت‌شده در Modrinth وصل می‌شود
  (چون predicate آن `~26.1` است).
- اگر یکی از نسخه‌ها هنوز در Modrinth ثبت نشده باشد، فقط همان یکی با هشدار رد می‌شود.

### گزینه‌ها

```bash
# نوع نسخه (alpha / beta / release) — پیش‌فرض از روی شماره‌ی نسخه تشخیص داده می‌شود
MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh --version-type beta

# اگر پروژه از قبل ساخته شده و آیدی آن را دارید
MODRINTH_PROJECT_ID=xxxxxxx MODRINTH_HAKULIB_PROJECT_ID=yyyyyyy MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh

# اگر نمی‌خواهید HakuLib آپلود شود
MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh --skip-hakulib

# فقط بررسی (بدون آپلود): نشان می‌دهد کدام JAR برای کدام نسخه استفاده می‌شود
MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh --from-dir dist --check

# تعیین دستی نام نسخه
MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh --version-number 0.2.0a-hotfix

# اگر نسخه‌ای با همان شماره از قبل روی سایت هست، رد شود (تکرار آپلود نشود)
MODRINTH_TOKEN=mrp_xxx ./scripts/publish-modrinth.sh --from-dir dist --skip-existing
```

> ورک‌فلو از `--skip-existing` استفاده می‌کند؛ یعنی اگر خودتان نسخه‌ای را دستی روی سایت آپلود
> کرده باشید، اجرای ورک‌فلو همان شماره را دوباره آپلود نمی‌کند و فقط نسخه‌های جدید را می‌فرستد.

## ۴) انتشار خودکار با GitHub Actions

> 🔒 **انتشار فقط دستی است.** این ورک‌فلو هیچ تریگر خودکاری ندارد؛ با `git push` یا زدن تگ `v*`
> هیچ‌چیز روی Modrinth آپلود نمی‌شود. فقط وقتی خودتان از تب **Actions → Publish to Modrinth →
> Run workflow** اجرا کنید، شروع می‌شود (و برای هر سه نسخه بیلد می‌گیرد).

۱. در مخزن: **Settings → Secrets and variables → Actions** و این Secretها را بسازید:
   - `MODRINTH_TOKEN` → همان توکن
   - `MODRINTH_PROJECT_ID` → آیدی پروژه‌ی Splitscreen LAN (از `https://modrinth.com/mod/splitscreen` بعد از ساخت)
   - `MODRINTH_HAKULIB_PROJECT_ID` → آیدی پروژه‌ی HakuLib
۲. از تب **Actions** ورک‌فلوی **Publish to Modrinth** را انتخاب و **Run workflow** را بزنید.

> هیچ تریگر خودکاری وجود ندارد: تگ زدن (`git tag v0.2.0a && git push origin v0.2.0a`) فقط
> **Release گیت‌هاب** را می‌سازد و به Modrinth دست نمی‌زند. آپلود تنها با کلیک خودتان روی
> Run workflow انجام می‌شود.
>
> اگر Secret تنظیم نشده باشد، ورک‌فلو بدون خطا از انتشار رد می‌شود.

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
- انتشار خودکار حذف شده است: هیچ تگی چیزی آپلود نمی‌کند، فقط اجرای دستی از Actions.

</div>
