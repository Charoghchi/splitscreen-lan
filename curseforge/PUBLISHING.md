<div dir="rtl">

# راهنمای انتشار روی CurseForge

همه‌ی ابزارها آماده است؛ فقط باید **دو پروژه** در سایت بسازید و یک توکن بگیرید. بعد از آن، هر وقت
خودتان بخواهید، یک اجرای دستی از تب Actions نسخه را برای هر سه نسخه‌ی ماینکرفت آپلود می‌کند.

## فایل‌های آماده

| فایل | کاربرد |
|---|---|
| `curseforge/description.md` | متن صفحه‌ی پروژه‌ی Splitscreen LAN (انگلیسی + بخش فارسی) |
| `curseforge/hakulib-description.md` | متن صفحه‌ی پروژه‌ی HakuLib |
| `modrinth/CHANGELOG.md` | متن تغییرات هر فایل آپلودشده (مشترک با Modrinth) |
| `modrinth/icon.png` و `modrinth/hakulib-icon.png` | آیکون‌ها (برای آپلود دستی در سایت) |
| `scripts/publish-curseforge.sh` | اسکریپت انتشار خودکار |
| `.github/workflows/publish-curseforge.yml` | انتشار **دستی** از تب Actions (با تگ هیچ‌چیز آپلود نمی‌شود) |

---

## ۰) دو پروژه بسازید (فقط یک‌بار، دستی)

> ⚠️ API کرس‌فورج **امکان ساختن پروژه ندارد**؛ پروژه‌های CurseForge فقط از پنل نویسنده ساخته می‌شوند.
> این کار را یک‌بار خودتان انجام دهید، بعد از آن همه‌چیز خودکار است.

۱. وارد `https://authors.curseforge.com` شوید (با همان حساب CurseForge).
۲. **Submit a Project** را بزنید و پروژه‌ی اول را بسازید:

| فیلد | مقدار |
|---|---|
| Game | Minecraft |
| Project name | `Splitscreen LAN` |
| Summary | `a Simple Mod Designed For Splitscreening.` |
| Categories | `Utility` + `Miscellaneous` |
| License | MIT |
| Editor | **Markdown** |

۳. در فیلد **Description** محتوای `curseforge/description.md` را کامل پیست کنید.
۴. همان مراحل را برای پروژه‌ی دوم تکرار کنید:

| فیلد | مقدار HakuLib |
|---|---|
| Project name | `HakuLib` |
| Summary | `Shared Fabric 26.3 library mod: universal SDL3 controller support, borderless window layout and config utilities.` |
| Categories | `Library` |
| License | MIT |
| Description | محتوای `curseforge/hakulib-description.md` |

۵. آیکون‌ها را از `modrinth/icon.png` و `modrinth/hakulib-icon.png` آپلود کنید.

> فایل‌های JAR را دستی آپلود **نکنید**؛ اسکریپت این کار را با برچسب‌های درست (`26.3`، `26.2`،
> `26.1.x`، `Fabric`، `Java 25`، `Client`) انجام می‌دهد.

---

## ۱) توکن نویسنده بسازید

۱. برو به `https://authors.curseforge.com` → تب **API Tokens**.
۲. در کادر **Create New Token** یک نام بدهید (مثلاً `github-actions`) و **Generate Token** را بزنید.
۳. توکن را از کارت **My API Tokens** کپی کنید (آیکون 📋).

> 🔑 **شکل توکن یک UUID است**، مثل `83f3811d-d7d3-485c-baa5-87334859aad6`.
> این را با **Project ID** (که یک عدد ساده است) قاطی نکنید — این دو تا جای کاملاً متفاوتی
> استفاده می‌شوند و رایج‌ترین اشتباه همین است.
>
> 🔒 توکن مثل رمز عبور است: **هرگز** آن را در چت، اسکرین‌شات، `gradle.properties` یا کامیت
> نگذارید. فقط در **Settings → Secrets → `CURSEFORGE_TOKEN`** یا در متغیر محیطی لحظه‌ای.
> اگر جایی لو رفت، از همان صفحه **Revoke** کنید و توکن تازه بسازید.

> ⚠️ دو نوع کلید وجود دارد و اشتباه‌گرفتن‌شان رایج‌ترین خطای این مرحله است:
> - ✅ **Author token** از `authors.curseforge.com` → همین برای آپلود لازم است (`X-Api-Token`).
> - ❌ **Core API key** از `console.curseforge.com` → فقط برای خواندن اطلاعات سایت است، آپلود نمی‌کند.
>
> اسکریپت اگر توکن نامعتبر باشد، خطای ۴۰۱/۴۰۳ می‌دهد و همین توضیح را نشان می‌دهد.

## ۲) آیدی عددی پروژه‌ها را پیدا کنید

> ⚠️ **آیدی پروژه‌ی CurseForge همیشه یک عدد است** — نه slug، نه UUID.
> (آیدی Modrinth رشته‌ی ۸ کاراکتری است، UUID هم اصلاً در CurseForge وجود ندارد؛
> اگر چنین چیزی گذاشته شود، آپلود با خطای ۴۰۴ رد می‌شود.)

آیدی عددی (`Project ID`) را از این‌جا بردارید: پنل نویسنده → پروژه → در سایدبار صفحه،
جلوی **Project ID** یک عدد است. همان عدد در کادر اطلاعات سمت راست صفحه‌ی عمومی پروژه هم هست.

اگر مقدار غیرعددی بگذارید، اسکریپت **خودش** سعی می‌کند slug را به عدد تبدیل کند
(از طریق `api.cfwidget.com`) و در لاگ می‌نویسد چه عددی پیدا کرد:

```bash
# اگر آیدی ندارید ولی slug پروژه را می‌دانید (curseforge_slug در gradle.properties)
./scripts/publish-curseforge.sh --check
# [i] Splitscreen LAN: slug 'splitscreen-lan' resolved to project id 1234567
```

اگر slug هم درست نباشد، اسکریپت با پیام دقیق می‌گوید کجا عدد را پیدا کنید.

## ۳) انتشار (یک دستور)

```bash
CURSEFORGE_TOKEN=توکن_شما \
CURSEFORGE_PROJECT_ID=1234567 \
CURSEFORGE_HAKULIB_PROJECT_ID=7654321 \
./scripts/publish-curseforge.sh --mc 26.3
```

اسکریپت به‌صورت خودکار:

- توکن را بررسی و لیست نسخه‌های مجاز CurseForge را می‌گیرد (همین درخواست، اعتبار توکن را هم چک می‌کند).
- آیدی عددی `26.3` / `26.2` / `26.1.x` و `Fabric` و `Java 25` و `Client` را پیدا می‌کند.
- JAR کتابخانه را روی پروژه‌ی **HakuLib** و JAR اصلی را روی پروژه‌ی **Splitscreen LAN** آپلود می‌کند.
- وابستگی‌ها را وصل می‌کند: `fabric-api` (اجباری) و `hakulib` (اجباری). اگر یکی از slugها درست نباشد،
  CurseForge آپلود را رد می‌کند؛ اسکریپت خودش یک‌بار **بدون** وابستگی‌ها دوباره تلاش می‌کند تا فایل از
  دست نرود.
- متن تغییرات را از `modrinth/CHANGELOG.md` می‌خواند و نام نسخه‌ی ماینکرفت را به آن اضافه می‌کند.

پیش‌نیاز: `bash`، `curl` و `jq`.

### گزینه‌ها

```bash
# فقط بررسی؛ هیچ فایلی آپلود نمی‌شود (توکن، نسخه‌ها، مسیر JARها را نشان می‌دهد)
./scripts/publish-curseforge.sh --check

# نام دقیق نسخه‌های مجاز CurseForge (اگر 26.x را پیدا نکرد)
./scripts/publish-curseforge.sh --list-versions 26
./scripts/publish-curseforge.sh --list-versions fabric

# نسخه‌ی بازی دیگر، یا JAR دستی، یا بدون آپلود کتابخانه
./scripts/publish-curseforge.sh --mc 26.2 --jar build/libs/splitscreen-lan-0.2.0a.jar
./scripts/publish-curseforge.sh --skip-hakulib
```

## ۴) انتشار خودکار با GitHub Actions

۱. در مخزن: **Settings → Secrets and variables → Actions** و این سه Secret را بسازید:

| Secret | مقدار |
|---|---|
| `CURSEFORGE_TOKEN` | توکن نویسنده (UUID، از تب API Tokens) |
| `CURSEFORGE_PROJECT_ID` | آیدی عددی Splitscreen LAN |
| `CURSEFORGE_HAKULIB_PROJECT_ID` | آیدی عددی HakuLib |

۲. یا آیدی‌ها را عمومی (بدون Secret) در `gradle.properties` بگذارید — آیدی پروژه اطلاعات حساسی نیست:

```properties
curseforge_slug=splitscreen-lan
curseforge_project_id=1234567
curseforge_hakulib_slug=hakulib
curseforge_hakulib_project_id=7654321
```

۳. از تب **Actions** ورک‌فلوی **Publish to CurseForge** را انتخاب و **Run workflow** را بزنید.

> 🔒 این ورک‌فلو **هیچ تریگر خودکاری** ندارد: زدن تگ `v*` هیچ‌چیز روی CurseForge آپلود نمی‌کند.
> فقط اجرای دستی خودتان آپلود را شروع می‌کند (۶ فایل: ۳ نسخه × ۲ پروژه). اگر Secret تنظیم نشده
> باشد، فقط یک پیام Notice می‌دهد و بدون خطا رد می‌شود.

اجرای دستی: **Actions → Publish to CurseForge → Run workflow** (فیلد `version_type` اختیاری است؛
اگر خالی بگذارید نوع نسخه از روی `mod_version` تشخیص داده می‌شود).

---

## عیب‌یابی خطاهای رایج

| خطا | معنی و راه‌حل |
|---|---|
| `HTTP 401/403` | توکن معتبر نیست یا **Core API key** داده‌اید؛ توکن *نویسنده* از `authors.curseforge.com` لازم است. |
| `'...' is not a numeric CurseForge project id` | UUID یا slug داده‌اید؛ باید همان عدد `Project ID` را بگذارید. |
| `that is UUID-shaped, so it looks like the API token` | توکن را اشتباهی در جای آیدی پروژه گذاشته‌اید. |
| `CURSEFORGE_TOKEN is all digits` | آیدی پروژه را اشتباهی در جای توکن گذاشته‌اید. |
| `HTTP 400 ... gameVersion` | آن نسخه‌ی ماینکرفت در CurseForge ثبت نشده؛ با `--list-versions 26` اسم دقیق را ببینید. |
| `Game dependency '...' does not exist` | slug وابستگی اشتباه است (اسکریپت خودش یک‌بار بدون وابستگی‌ها آپلود می‌کند و موفق می‌شود). |
| `HTTP 404` روی `upload-file` | آیدی پروژه اشتباه است یا پروژه هنوز ساخته نشده. |
| `HTTP 413` | حجم فایل بیشتر از حد مجاز CurseForge است. |

---

## نکته‌های مهم CurseForge

- **صف بازبینی:** برخلاف Modrinth، فایل‌ها بلافاصله منتشر نمی‌شوند؛ بعد از آپلود وضعیت
  *Under Review* دارند و پس از تأیید روی سایت ظاهر می‌شوند. معمولاً چند ساعت تا چند روز.
- **نسخه‌ی ماینکرفت باید در CurseForge ثبت شده باشد.** اگر `26.3` هنوز اضافه نشده، اسکریپت در GitHub
  Actions فقط برای همان نسخه هشدار می‌دهد و رد می‌شود (`--allow-missing-game-version`) و بقیه نسخه‌ها
  آپلود می‌شوند. برای اضافه‌شدن نسخه‌ی جدید به CurseForge یک تیکت در `support.curseforge.com` بزنید.
- **آپلود دوباره، فایل جدید می‌سازد** (نسخه‌ی قبلی پاک نمی‌شود). اسکریپت عمداً هیچ چیزی را حذف
  نمی‌کند؛ برای پاک‌کردن فایل از صفحه‌ی پروژه → **Files** → سطل زباله استفاده کنید.
- متن توضیحات را بعداً می‌توانید هر وقت از پنل نویسنده ویرایش کنید؛ فایل `curseforge/description.md`
  نسخه‌ی مرجع است.
- لایسنس پروژه باید MIT باشد (همان لایسنس مخزن).

</div>

<div dir="rtl">

## الگوی نسخه‌گذاری (مشترک با Modrinth)

| نسخه | تگ GitHub | نوع فایل در CurseForge |
|---|---|---|
| `0.2.0a` | `v0.2.0a` | alpha |
| `0.2.0a.1` | `v0.2.0a.1` | alpha |
| `0.5.0b` | `v0.5.0b` | beta |
| `1.0.0` | `v1.0.0` | release |

- برای نسخه‌ی جدید فقط `mod_version` در `gradle.properties` را عوض کنید.
- نوع نسخه (alpha / beta / release) خودکار از روی همان مقدار تشخیص داده می‌شود.

</div>
