<h1 align="center">Splitscreen LAN</h1>

<p align="center"><b>a Simple Mod Designed For Splitscreening.</b></p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-26.3%20%7C%2026.2%20%7C%2026.1.x-3fb950?style=flat-square" alt="Minecraft 26.3 / 26.2 / 26.1.x">
  <img src="https://img.shields.io/badge/Loader-Fabric-dbad4b?style=flat-square" alt="Fabric">
  <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT">
</p>

---

Play **2, 3 or 4 players at the same time on one PC**, with each player getting their own borderless window, their own keyboard & mouse or controller, and their own camera.

No Mixins. No core changes. Built to keep working inside huge modpacks.

### How it works

- **One window per player.** Every extra player gets a real second Minecraft instance, automatically tiled side by side and joined straight into the host world over loopback LAN.
- **Any controller.** Xbox, PlayStation, Switch Pro, Steam Deck, 8BitDo — plus generic / DirectInput devices. Only the devices you actually have plugged in are listed.
- **Any input mix.** Give Player 1 keyboard & mouse and Player 2–4 controllers, or all four on controllers. Fully remappable per player.
- **No mouse needed on a controller.** In every menu the right stick drives a soft cursor: **A** click, **X** right click, **LB/RB** scroll, **L3** quick-move a stack (shift + click), **B** close. The hardware pointer is hidden per window while a controller owns it.
- **Layouts.** Horizontal, Vertical, 2×2 Grid, Focus Top and Focus Left, with an adjustable window gap.

### Requirements

| | |
|---|---|
| Minecraft | **26.3**, **26.2**, **26.1.x** (one jar for all of them) |
| Loader | Fabric Loader **0.20.1+** |
| Java | **25+** |
| Required | [Fabric API](https://modrinth.com/mod/fabric-api), [HakuLib](https://modrinth.com/mod/hakulib) |
| Also on | [CurseForge](https://www.curseforge.com/minecraft/mc-mods/splitscreen-lan) |
| Optional | [Mod Menu](https://modrinth.com/mod/modmenu) (for the config button) |

### How to play

1. Open a singleplayer world as Player 1.
2. Press any button on a second controller → a console-style prompt appears at the top of the screen.
3. Confirm, type a username, and Player 2 drops into the world in their own tiled window.
4. Repeat for Player 3 and Player 4.

Settings: **Pause Menu → Splitscreen...**, or **Mod Menu → Config**. Shortcuts: `F8` toggle, `F9` cycle layout, `F10` settings.

### Notes

- Splitscreen resets to its default (on) whenever you leave a world or restart the game — no stuck states.
- Config lives in `config/splitscreen-lan.json`.
- Windows are locked together (always-on-top, non-resizable, 0 px gap by default) so the tiled view never drifts apart.

---

<div dir="rtl">

## فارسی

**یک مود ساده که اسپلیت‌اسکرین را به ماینکرفت اضافه می‌کند.**

با این مود می‌توانید **۲ تا ۴ بازیکن** را همزمان روی یک کامپیوتر بازی کنید؛ هر بازیکن پنجره‌ی مخصوص خودش، ماوس و کیبورد یا دسته‌ی بازی مخصوص خودش و دوربین مستقل خودش را دارد.

### قابلیت‌ها

- **یک پنجره برای هر بازیکن:** بازیکنان دوم تا چهارم در پنجره‌های جداگانه و بدون حاشیه، کنار هم چیده می‌شوند و مستقیم به دنیای بازیکن اول وصل می‌شوند.
- **پشتیبانی از همه‌ی دسته‌ها:** ایکس‌باکس، پلی‌استیشن، نینتندو سوییچ، استیم‌دک، ۸بیت‌دو و حتی دسته‌های DirectInput عمومی. فقط دستگاه‌هایی که واقعاً وصل هستند نمایش داده می‌شوند.
- **ترکیب آزاد ورودی:** بازیکن اول با ماوس و کیبورد، بقیه با دسته — یا هر ترکیب دیگری که بخواهید. تنظیم دکمه‌ها برای هر بازیکن جداگانه است.
- **بدون نیاز به ماوس واقعی برای بازیکن دسته‌ای:** داخل همه‌ی منوها استیک راست یک نشانگر نرم را حرکت می‌دهد: **A** کلیک، **X** کلیک راست، **LB/RB** اسکرول، **L3** انتقال سریع استک (معادل Shift + کلیک) و **B** بستن منو. نشانگر واقعی سیستم هم فقط داخل همان پنجره پنهان می‌شود.
- **چیدمان‌های مختلف:** افقی، عمودی، شبکه‌ی ۲×۲، تمرکز بالا و تمرکز چپ، همراه با فاصله‌ی قابل تنظیم بین پنجره‌ها.

### پیش‌نیازها

- ماینکرفت **26.3 / 26.2 / 26.1.x** با **یک فایل jar** برای همه، لودر Fabric **0.20.1+** و جاوا **25+**
- مودهای ضروری: **Fabric API** و **HakuLib**
- اختیاری: **Mod Menu** (برای دکمه‌ی تنظیمات)

### نحوه‌ی استفاده

۱. به‌عنوان بازیکن اول یک دنیای تک‌نفره باز کنید.
۲. روی دسته‌ی دوم دکمه‌ای فشار دهید تا پیغام ورود بالای صفحه ظاهر شود.
۳. تأیید کنید و نام کاربری را وارد کنید تا بازیکن دوم در پنجره‌ی خودش وارد دنیا شود.
۴. برای بازیکن سوم و چهارم همین کار را تکرار کنید.

تنظیمات: **منوی Pause ← Splitscreen...** یا **Mod Menu ← Config**. کلیدهای میان‌بر: `F8` روشن/خاموش، `F9` تغییر چیدمان، `F10` تنظیمات.

</div>

---

<p align="center"><a href="https://github.com/Charoghchi/splitscreen-lan">Source on GitHub</a> · MIT License</p>
