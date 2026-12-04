### English اینگلیسی:

# Splitscreen LAN

A lightweight, mod-friendly single-window LAN split-screen mod for **Minecraft 26.3 (Fabric)** supporting **2 to 4 players** with independent per-player input configuration, universal controller support, toggleable layouts, aspect-ratio correction, and per-viewport HUDs.

> **Status:** Active development (`0.1.0-alpha.1`)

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
- **Dependency:** Fabric API (`0.165.2+26.3` or newer)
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

---

## License

Licensed under the [MIT License](LICENSE).
