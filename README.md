### English (اینگلیسی)

# Splitscreen LAN

A lightweight, mod-friendly single-window LAN split-screen mod for **Minecraft 26.3 / 26.2 / 26.1.x (Fabric)** supporting **2 to 4 players** with independent per-player input configuration, universal controller support, toggleable layouts, aspect-ratio correction, and per-viewport HUDs.

> **Status:** Active development (`0.2.0a`) — Minecraft **26.3**, **26.2**, **26.1.x**

<p>
  <a href="https://modrinth.com/mod/splitscreen"><img src="https://img.shields.io/badge/Download-Modrinth-1bd96a?style=for-the-badge&logo=modrinth&logoColor=white" alt="Download on Modrinth"></a>
  <a href="https://www.curseforge.com/minecraft/mc-mods/splitscreen-lan"><img src="https://img.shields.io/badge/Download-CurseForge-F16436?style=for-the-badge&logo=curseforge&logoColor=white" alt="Download on CurseForge"></a>
</p>

---

## Features

- **2 to 4 Players in One Window:** Supports 2, 3, or 4 local player slots.
- **Borderless Full-Screen Tiling:** Every window is borderless and covers the **whole display**, taskbar included — tiling no longer stops at the usable desktop area.
- **Linked Windows:** Open or close any window and the remaining ones re-attach to the tiled arrangement by themselves. Nothing is locked in place: the windows stay movable, and the layout snaps back when the set of players changes.
- **Toggleable Layouts:** Switch seamlessly between **Horizontal**, **Vertical**, **2×2 Grid**, **Focus Top (1+2)**, and **Focus Left (1+2)**.
- **Per-Player Input Configuration:** Every player can independently choose **Keyboard & Mouse** or any connected **Controller** directly in-game.
- **Universal Controller Support (SDL3):**
  - Standard gamepads: **Xbox** (360 / One / Series X|S), **PlayStation** (DualShock 4 / DualSense), **Nintendo Switch** (Pro / Joy-Con), **Steam Deck**, **8BitDo**, **Logitech**, etc.
  - Generic / DirectInput USB & Bluetooth controllers and adapters via automatic `SDLJoystick` fallback.
  - Only **actually detected** devices are listed — with per-player **Deadzone**, **Look Sensitivity**, and **Invert Y-Axis** controls.
- **Controller Mouse (no physical mouse needed):** in any menu, a controller player uses a soft cursor driven by the **right stick**:
  - **A / Cross** — left click (hold to drag stacks) · **X / Square** — right click (split stacks) · **LB / RB** — scroll lists and tabs
  - **L3** — quick move the stack under the cursor (same as shift + click) · **B / Circle** or **Start** — close the menu
  - The pointer is drawn by the mod inside that split-screen window only, and the hardware pointer is hidden while a controller owns the window.
  - All of these buttons can be remapped per player in **Pause Menu → Splitscreen... → Controller Controls...**
- **Zero-Conflict Modpack Design:** Built with Fabric API events (`ScreenEvents`, `HudElementRegistry`, `KeyMappingHelper`) and scoped viewport state so it stays compatible even in **500+ mod** modpacks.
- **Bilingual Support:** English (`en_us`) and Persian (`fa_ir`).

---

## Requirements

- **Minecraft:** `26.3`, `26.2` or `26.1.x`
- **Mod Loader:** Fabric Loader `0.20.1` or newer
- **Dependency:** Fabric API & **HakuLib** (`0.1.1b` or newer) — **one jar for 26.1.x, 26.2 and 26.3**
- **Java:** Java `25` or newer

---

## Controls & Settings

- Open **Pause Menu → Splitscreen...** (or press **`F10`**) to configure players, layout, and per-player input devices.
- **`F8`** — Toggle Splitscreen ON / OFF
- **`F9`** — Cycle Splitscreen Layout
- **`F10`** — Open Splitscreen Settings
- **In menus (controller players):** left **or** right stick = cursor (appears as soon as you press a pad button), **A** click, **X** right click, **LB/RB** scroll, **L3** quick move, **B/Start** close. The system pointer is hidden only while the pad is in use.

Settings are automatically saved to `config/splitscreen-lan.json`.

---

## Building from Source

```bash
gradle build
```

The compiled mod JAR will be output to `build/libs/`.

### Publishing

- **Modrinth** — [`modrinth/PUBLISHING.md`](modrinth/PUBLISHING.md) · `scripts/publish-modrinth.sh`
- **CurseForge** — [`curseforge/PUBLISHING.md`](curseforge/PUBLISHING.md) · `scripts/publish-curseforge.sh`

Both run **manually only** (Actions → Run workflow) — nothing is ever uploaded on its own, and a `v*` tag only creates the GitHub release.



## License

Licensed under the [MIT License](LICENSE).

---

<div dir="rtl">

### فارسی (Persian):

# Splitscreen LAN (اسپلیت‌اسکرین لن)

یک مود سبک و بدون تداخل برای **بازی چندنفره به صورت تقسیم صفحه (Splitscreen)** در **Minecraft 26.3 / 26.2 / 26.1.x (Fabric)** با پشتیبانی از **۲ تا ۴ بازیکن**، تنظیم مستقل ورودی برای هر بازیکن، پشتیبانی از تمام مدل‌های دسته‌های بازی، چیدمان‌های قابل تغییر و HUD اختصاصی.

> **وضعیت:** در حال توسعه (`0.2.0a`) — ماینکرفت **26.3**، **26.2** و **26.1.x**

**دانلود:** [Modrinth](https://modrinth.com/mod/splitscreen) · [CurseForge](https://www.curseforge.com/minecraft/mc-mods/splitscreen-lan) · [GitHub Releases](https://github.com/Charoghchi/splitscreen-lan/releases)

---

## قابلیت‌ها

- **پشتیبانی از ۲ تا ۴ بازیکن همزمان:** اجرای بازی چندنفره محلی روی LAN با چیدمان خودکار و بدون حاشیه (Borderless).
- **چیدمان‌های متنوع (Layouts):** تغییر سریع بین حالت‌های **افقی**، **عمودی**، **شبکه‌ای ۲×۲**، **تمرکز بالا (۱+۲)** و **تمرکز چپ (۱+۲)**.
- **تنظیم مستقل ورودی برای هر بازیکن:** هر بازیکن می‌تواند به دلخواه **کیبورد و ماوس** یا **هر نوع دسته‌ی بازی** را برای خودش انتخاب کند.
- **پشتیبانی همه‌جانبه از تمام دسته‌های بازی (از طریق HakuLib + SDL3):**
  - دسته‌های استاندارد: **Xbox** (360 / One / Series X|S)، **PlayStation** (DualShock 4 / DualSense PS5)، **Nintendo Switch**، **Steam Deck**، **8BitDo**، **Logitech** و ...
  - دسته‌های معمولی، قدیمی و غیر‌استاندارد (DirectInput، تبدیل‌های USB و دسته‌های متفرقه) از طریق پشتیبانی خودکار `SDLJoystick`.
  - نمایش **فقط دستگاه‌های واقعاً متصل‌شده** با امکان تنظیم **Deadzone**، **حساسیت دوربین** و **Invert Y-Axis** برای هر بازیکن.
- **ماوس دسته‌ی بازی (بدون نیاز به ماوس واقعی):** داخل منوها، بازیکنِ دسته‌ای یک نشانگر نرم دارد که با **استیک راست** حرکت می‌کند:
  - **A / ✕** — کلیک چپ (نگه‌داشتن = کشیدنِ آیتم) · **X / □** — کلیک راست (تقسیم استک) · **LB / RB** — اسکرول لیست‌ها و تب‌ها
  - **L3** — انتقال سریع استکِ زیر نشانگر (معادل Shift + کلیک) · **B / ○** یا **Start** — بستن منو
  - نشانگر فقط داخل همان پنجره‌ی split-screen کشیده می‌شود و نشانگر واقعی سیستم تا زمانی که دسته کنترل پنجره را در دست دارد پنهان می‌ماند.
  - همه‌ی این دکمه‌ها برای هر بازیکن از مسیر **منوی Pause ← Splitscreen... ← Controller Controls...** قابل تغییر است.
- **پیغام خودکار اتصال دسته به سبک کنسول:** با زدن هر دکمه روی دسته‌ی دوم، پیغام پیکسلی اتصال (با آیکون‌های PlayStation `✕ / ○` یا Xbox `A / B`) نمایش داده می‌شود و بازیکن می‌تواند نام دلخواه خود را وارد کرده و مستقیم وارد دنیای LAN شود.
- **سازگار با مادپک‌های سنگین (+۵۰۰ مود):** طراحی بدون تداخل (Zero-Conflict) با استفاده از رویدادهای استاندارد Fabric API.
- **پشتیبانی دو‌زبانه:** انگلیسی (`en_us`) و فارسی (`fa_ir`).

---

## پیش‌نیازها

- **ماینکرفت:** `26.3`، `26.2` یا `26.1.x`
- **ماد لودر:** Fabric Loader نسخه `0.20.1` یا جدیدتر
- **وابستگی‌ها:** **Fabric API** و **HakuLib** (`0.1.1b` یا جدیدتر) — **یک فایل jar برای 26.1.x و 26.2 و 26.3**
- **جاوا:** Java `25` یا جدیدتر

---

## کنترل‌ها و تنظیمات

- از منوی **Pause (Esc) ← Splitscreen...** یا با زدن کلید **`F10`** وارد تنظیمات مود شوید.
- **`F8`** — فعال / غیرفعال‌سازی سریع Splitscreen
- **`F9`** — تغییر چیدمان صفحه (Layout)
- **`F10`** — باز کردن صفحه تنظیمات مود
- **داخل منوها (برای بازیکن دسته‌ای):** استیک چپ **یا** راست = نشانگر (به‌محض زدن یک دکمهٔ دسته ظاهر می‌شود)، **A** کلیک، **X** کلیک راست، **LB/RB** اسکرول، **L3** انتقال سریع، **B/Start** بستن منو. نشانگر سیستم فقط وقتی دسته در حال استفاده است پنهان می‌شود.

تنظیمات به صورت خودکار در فایل `config/splitscreen-lan.json` ذخیره می‌شوند.



## لایسنس

منتشرشده تحت لایسنس متن‌باز [MIT License](LICENSE).

</div>
