# Splitscreen LAN 0.1.0-alpha.1

First public alpha for **Minecraft 26.3 (Fabric)**.

### Play

- 2 to 4 players on one PC, one borderless window per player, auto-tiled and joined into the host world over loopback LAN.
- Layouts: Horizontal, Vertical, 2×2 Grid, Focus Top, Focus Left — with configurable window gap (0 px by default).
- Console-style join prompt: press any button on a spare controller, confirm, type a username, and the guest window opens.
- "Please wait" banner at the top of the screen while a joining player's window boots.

### Input

- Per-player choice of Keyboard & Mouse or any detected controller.
- Xbox / PlayStation / Switch Pro / Steam Deck / 8BitDo plus generic DirectInput joysticks via SDL3.
- Per-player deadzone, look sensitivity, invert Y, and full controller button remapping.
- Smooth per-frame right-stick camera, continuous block mining while unfocused, and no unfocused FPS throttling.

### Quality of life

- Zero Mixins — designed to stay stable in very large modpacks.
- Always-on-top, non-resizable, seamlessly locked windows that tile correctly from windowed, maximized or fullscreen.
- Auto-LAN for singleplayer worlds, automatic reset to singleplayer on world exit or restart.
- Mod Menu config screen (same UI as Pause Menu → Splitscreen...).
- English and Persian (فارسی) localization.

### Requirements

Minecraft 26.3 · Fabric Loader 0.20.1+ · Java 25+ · Fabric API 0.165.2+26.3 · FerriteCore · HakuLib 0.1.0
