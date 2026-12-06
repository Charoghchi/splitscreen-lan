### English (اینگلیسی)

# Splitscreen LAN

A lightweight, mod-friendly single-window LAN split-screen mod for **Minecraft 26.3 (Fabric)** supporting **2 to 4 players** with independent per-player input configuration, universal controller support, toggleable layouts, aspect-ratio correction, and per-viewport HUDs.

> **Status:** Active development (`0.1.0-alpha.1`)

<p>
  <a href="https://modrinth.com/mod/splitscreen-lan"><img src="https://img.shields.io/badge/Download-Modrinth-1bd96a?style=for-the-badge&logo=modrinth&logoColor=white" alt="Download on Modrinth"></a>
</p>

---

## Features

- **2 to 4 Players in One Window:** Supports 2, 3, or 4 local player slots.
- **Toggleable Layouts:** Switch seamlessly between **Horizontal**, **Vertical**, **2×2 Grid**, **Focus Top (1+2)**, and **Focus Left (1+2)**.
- **Per-Player Input Configuration:** Every player can independently choose **Keyboard & Mouse** or any connected **Controller** directly in-game.
- **Universal Controller Support (SDL3):**
  - Standard gamepads: **Xbox** (360 / One / Series X|S), **PlayStation** (DualShock 4 / DualSense), **Nintendo Switch** (Pro / Joy-Con), **Steam Deck**, **8BitDo**, **Logitech**, etc.
  - Generic / DirectInput USB & Bluetooth controllers and adapters via automatic `SDLJoystick` fallback.
  - Only **actually detected** devices are listed — with per-player **Deadzone**, **Look Sensitivity**, and **Invert Y-Axis** controls.
- **Zero-Conflict Modpack Design:** Built with Fabric API events (`ScreenEvents`, `HudElementRegistry`, `KeyMappingHelper`) and scoped viewport state so it stays compatible even in **500+ mod** modpacks.
- **Bilingual Support:** English (`en_us`) and Persian (`fa_ir`).

---

## Requirements

- **Minecraft:** `26.3`
- **Mod Loader:** Fabric Loader `0.20.1` or newer
- **Dependency:** Fabric API (`0.165.2+26.3` or newer) & **HakuLib** (`0.1.0` or newer)
- **Java:** Java `25` or newer

---

## Controls & Settings

- Open **Pause Menu → Splitscreen...** (or press **`F10`**) to configure players, layout, and per-player input devices.
- **`F8`** — Toggle Splitscreen ON / OFF
- **`F9`** — Cycle Splitscreen Layout
- **`F10`** — Open Splitscreen Settings

Settings are automatically saved to `config/splitscreen-lan.json`.

---

## Building from Source

```bash
gradle build
```

The compiled mod JAR will be output to `build/libs/`.



## License

Licensed under the [MIT License](LICENSE).

---

<div dir="rtl">

### فارسی (Persian):

# Splitscreen LAN (اسپلیت‌اسکرین لن)

یک مود سبک و بدون تداخل برای **بازی چندنفره به صورت تقسیم صفحه (Splitscreen)** در **Minecraft 26.3 (Fabric)** با پشتیبانی از **۲ تا ۴ بازیکن**، تنظیم مستقل ورودی برای هر بازیکن، پشتیبانی از تمام مدل‌های دسته‌های بازی، چیدمان‌های قابل تغییر و HUD اختصاصی.

> **وضعیت:** در حال توسعه (`0.1.0-alpha.1`)

---

## قابلیت‌ها

- **پشتیبانی از ۲ تا ۴ بازیکن همزمان:** اجرای بازی چندنفره محلی روی LAN با چیدمان خودکار و بدون حاشیه (Borderless).
- **چیدمان‌های متنوع (Layouts):** تغییر سریع بین حالت‌های **افقی**، **عمودی**، **شبکه‌ای ۲×۲**، **تمرکز بالا (۱+۲)** و **تمرکز چپ (۱+۲)**.
- **تنظیم مستقل ورودی برای هر بازیکن:** هر بازیکن می‌تواند به دلخواه **کیبورد و ماوس** یا **هر نوع دسته‌ی بازی** را برای خودش انتخاب کند.
- **پشتیبانی همه‌جانبه از تمام دسته‌های بازی (از طریق HakuLib + SDL3):**
  - دسته‌های استاندارد: **Xbox** (360 / One / Series X|S)، **PlayStation** (DualShock 4 / DualSense PS5)، **Nintendo Switch**، **Steam Deck**، **8BitDo**، **Logitech** و ...
  - دسته‌های معمولی، قدیمی و غیر‌استاندارد (DirectInput، تبدیل‌های USB و دسته‌های متفرقه) از طریق پشتیبانی خودکار `SDLJoystick`.
  - نمایش **فقط دستگاه‌های واقعاً متصل‌شده** با امکان تنظیم **Deadzone**، **حساسیت دوربین** و **Invert Y-Axis** برای هر بازیکن.
- **پیغام خودکار اتصال دسته به سبک کنسول:** با زدن هر دکمه روی دسته‌ی دوم، پیغام پیکسلی اتصال (با آیکون‌های PlayStation `✕ / ○` یا Xbox `A / B`) نمایش داده می‌شود و بازیکن می‌تواند نام دلخواه خود را وارد کرده و مستقیم وارد دنیای LAN شود.
- **سازگار با مادپک‌های سنگین (+۵۰۰ مود):** طراحی بدون تداخل (Zero-Conflict) با استفاده از رویدادهای استاندارد Fabric API.
- **پشتیبانی دو‌زبانه:** انگلیسی (`en_us`) و فارسی (`fa_ir`).

---

## پیش‌نیازها

- **ماینکرفت:** `26.3`
- **ماد لودر:** Fabric Loader نسخه `0.20.1` یا جدیدتر
- **وابستگی‌ها:** **Fabric API** (`0.165.2+26.3` یا جدیدتر) و **HakuLib** (`0.1.0` یا جدیدتر)
- **جاوا:** Java `25` یا جدیدتر

---

## کنترل‌ها و تنظیمات

- از منوی **Pause (Esc) ← Splitscreen...** یا با زدن کلید **`F10`** وارد تنظیمات مود شوید.
- **`F8`** — فعال / غیرفعال‌سازی سریع Splitscreen
- **`F9`** — تغییر چیدمان صفحه (Layout)
- **`F10`** — باز کردن صفحه تنظیمات مود

تنظیمات به صورت خودکار در فایل `config/splitscreen-lan.json` ذخیره می‌شوند.



## لایسنس

منتشرشده تحت لایسنس متن‌باز [MIT License](LICENSE).

</div>
