# Splitscreen LAN

**a Simple Mod Designed For Splitscreening.**

![Minecraft 26.3](https://img.shields.io/badge/Minecraft-26.3%20%7C%2026.2%20%7C%2026.1.x-3fb950?style=flat-square)
![Fabric](https://img.shields.io/badge/Loader-Fabric-dbad4b?style=flat-square)
![License MIT](https://img.shields.io/badge/License-MIT-blue?style=flat-square)

Play **2, 3 or 4 players at the same time on one PC**, with each player getting their own borderless
window, their own keyboard & mouse or controller, and their own camera.

No Mixins. No core changes. Built to keep working inside huge modpacks.

## How it works

- **One window per player.** Every extra player gets a real second Minecraft instance, automatically
  tiled side by side and joined straight into the host world over loopback LAN.
- **Any controller.** Xbox, PlayStation, Switch Pro, Steam Deck, 8BitDo — plus generic / DirectInput
  devices. Only the devices you actually have plugged in are listed.
- **Any input mix.** Give Player 1 keyboard & mouse and Player 2–4 controllers, or all four on
  controllers. Fully remappable per player.
- **Layouts.** Horizontal, Vertical, 2×2 Grid, Focus Top and Focus Left, with an adjustable window gap.
- **Two languages.** English and Persian (فارسی).

## Requirements

| | |
|---|---|
| Minecraft | **26.3**, **26.2** or **26.1.x** |
| Loader | Fabric Loader **0.20.1+** |
| Java | **25+** |
| Required | [Fabric API](https://www.curseforge.com/minecraft/mc-mods/fabric-api), **HakuLib** (separate download) |
| Optional | [Mod Menu](https://modrinth.com/mod/modmenu) (for the config button) |

## How to play

1. Open a singleplayer world as Player 1.
2. Press any button on a second controller — a console-style prompt appears at the top of the screen.
3. Confirm, type a username, and Player 2 drops into the world in their own tiled window.
4. Repeat for Player 3 and Player 4.

Settings: **Pause Menu → Splitscreen...**, or **Mod Menu → Config**.
Shortcuts: `F8` toggle, `F9` cycle layout, `F10` settings.

## Notes

- Splitscreen resets to its default (on) whenever you leave a world or restart the game — no stuck states.
- Your settings (players, layouts, per-player input, guest RAM, labels) live in `config/splitscreen-lan.json`.
- Windows are locked together (always-on-top, non-resizable, 0 px gap by default) so the tiled view never
  drifts apart.
- Guest instances start with a capped amount of RAM (768 MB by default, configurable) so a 4-player
  session stays light.
- If you hit an issue, please report it on the [issue tracker](https://github.com/Charoghchi/splitscreen-lan/issues)
  with your `logs/latest.log`.

---

<div dir="rtl">

## فارسی

**یک مود ساده که اسپلیت‌اسکرین را به ماینکرفت اضافه می‌کند.**

با این مود می‌توانید **۲ تا ۴ بازیکن** را هم‌زمان روی یک کامپیوتر بازی کنید؛ هر بازیکن پنجرهٔ مخصوص
خودش، ماوس و کیبورد یا دستهٔ بازی مخصوص خودش و دوربین مستقل خودش را دارد.

### قابلیت‌ها

- **یک پنجره برای هر بازیکن:** بازیکنان دوم تا چهارم در پنجره‌های جداگانه و بدون حاشیه، کنار هم
  چیده می‌شوند و مستقیم به دنیای بازیکن اول وصل می‌شوند.
- **پشتیبانی از همهٔ دسته‌ها:** ایکس‌باکس، پلی‌استیشن، نینتندو سوییچ، استیم‌دک، ۸بیت‌دو و حتی
  دسته‌های DirectInput عمومی. فقط دستگاه‌هایی که واقعاً وصل هستند نمایش داده می‌شوند.
- **ترکیب آزاد ورودی:** بازیکن اول با ماوس و کیبورد، بقیه با دسته — یا هر ترکیب دیگری که بخواهید.
  تنظیم دکمه‌ها برای هر بازیکن جداگانه است.
- **چیدمان‌های مختلف:** افقی، عمودی، شبکه‌ای ۲×۲، تمرکز بالا و تمرکز چپ، همراه با فاصلهٔ قابل تنظیم
  بین پنجره‌ها.
- **بدون تداخل:** طراحی‌شده برای مادپک‌های سنگین (۵۰۰+ مود) و بدون هیچ تغییر هسته‌ای در بازی.

### پیش‌نیازها

- ماینکرفت **26.3**، **26.2** یا **26.1.x** — لودر Fabric **0.20.1+** — جاوا **25+**
- مودهای ضروری: **Fabric API** و **HakuLib** (دانلود جداگانه)
- اختیاری: **Mod Menu** (برای دکمهٔ تنظیمات)

### نحوهٔ استفاده

۱. به‌عنوان بازیکن اول یک دنیای تک‌نفره باز کنید.
۲. روی دستهٔ دوم دکمه‌ای فشار دهید تا پیغام ورود بالای صفحه ظاهر شود.
۳. تأیید کنید و نام کاربری را وارد کنید تا بازیکن دوم در پنجرهٔ خودش وارد دنیا شود.
۴. برای بازیکن سوم و چهارم همین کار را تکرار کنید.

تنظیمات: **منوی Pause ← Splitscreen...** یا **Mod Menu ← Config**.
کلیدهای میان‌بر: `F8` روشن/خاموش، `F9` تغییر چیدمان، `F10` تنظیمات.

</div>

---

Source, roadmap and issue tracker: [github.com/Charoghchi/splitscreen-lan](https://github.com/Charoghchi/splitscreen-lan) · MIT License
