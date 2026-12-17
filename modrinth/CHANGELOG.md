# Splitscreen LAN 0.3.0a

Third alpha, focused on the one thing that kept breaking: getting guests into the world - plus the first
half of full controller support: **a controller player no longer needs a mouse.**

### HakuLib 0.1.1b — first official release

The shared library behind this mod is now its own project. HakuLib holds the parts that are not
split-screen specific: universal SDL3 controller support (standard pads + generic joysticks, with
background input and raw button access), borderless window layout, pointer hiding, JSON config
storage and viewport math. Client only, **no Mixins**, MIT, **one jar for 26.1.x / 26.2 / 26.3**.
Grab it from [modrinth.com/mod/hakulib](https://modrinth.com/mod/hakulib) — `0.3.0a` requires
**0.1.1b or newer**.

### One jar for every version

- **Minecraft stays one file.** 26.1.x, 26.2 and 26.3 now share a single `splitscreen-lan` jar (and a
  single `hakulib` jar). There is no "which file do I need?" any more: drop both jars in `mods`.
- **Fixed on 26.2 and 26.1.x.** The mod used to look game members up by their readable names, but a
  running game renames everything (`method_25402`, `field_xxxx`). Screen opening, mining with the
  trigger and the FPS-throttle fix therefore silently did nothing on those versions. Every lookup is
  now done by **shape** or with a **direct call**, so the same code works on all three versions.

### Added

- **Every launch starts clean.** Split-screen state and the configured guest players are reset when the
  game starts, so you no longer reopen the game into a "split-screen is on" layout with only one window
  and no idea why. Layout and spacing preferences are kept.
- **The controller cursor only shows up when you use the controller.** Menus, the title screen and the
  desktop keep the normal mouse hand until you press a button on the pad; touching the real mouse gives
  control straight back.
- **Both sticks move the cursor.** Left stick and right stick both work in menus (and the cursor is
  faster than before).
- **Smooth camera.** The view used to be rotated twice per tick - once at 20 TPS and once per frame -
  which is exactly why it felt slow and blocky. Only the per-frame pass is left, with a higher gain, and
  the stick is now read on every frame instead of every tick.
- **Virtual mouse for controller players.** Open any menu - inventory, pause, chat-free screens, even this
  mod's own settings - and the right stick moves a soft cursor that the mod draws itself:
  - **A / Cross** left click (hold and move to drag stacks), **X / Square** right click (split stacks),
    **LB / RB** scrolls lists, tabs and hovered slot stacks, **L3** quick-moves the stack under the cursor
    (the console version of shift + click), **B / Circle** or **Start** closes the menu.
  - Hover, tooltips, slot highlighting and sliders all follow the virtual cursor, because the mod feeds real
    `mouseMoved` / `mouseClicked` / `mouseDragged` / `mouseScrolled` events into whatever screen is open.
  - The hardware pointer is hidden per window while a controller is in charge, and comes back instantly if
    you touch the real mouse.
  - Every one of those buttons is remappable per player under **Controller Controls...**.
- **Zero Mixins, still.** The cursor and the drawing use Fabric API events (`ScreenEvents.afterExtract`) and
  reflection against the running game classes, so it keeps working in 500+ mod modpacks and on OpenGL and
  Vulkan with no conflicts.

### Performance

- **Guest windows are no longer starved of memory.** Secondary players used to launch with a
  `-Xmx768M` heap on `SerialGC`. A modern client in that budget sits in permanent garbage collection,
  which is why a second window could drop to single-digit frame rates. Guests now get **3072 MB** and
  **G1GC** by default, and `Guest RAM` in the settings screen can be raised to 6144 MB.
- **Guests also render cheaper.** A guest window caps itself at **60 FPS** and an **8 chunk** render
  distance, borrowed in memory only and handed back when the window stops being a guest, so your
  `options.txt` is never rewritten by a second instance.

### Window management

- **Windows are linked and locked.** A tiled window can no longer be dragged or resized away from its
  slot: it snaps back within a quarter of a second. Minimising **any** window minimises the whole set,
  and restoring it brings the set back - the host follows its guests, guests follow the host. Windows
  still stay borderless and fill the monitor.
- **Auto-LAN starts off and stays off.** The world is only opened to LAN when a player actually joins,
  never on world load, and a leftover `autoLan=true` in an old config file is cleared on startup.

### Fixed

- **Auto-LAN now really opens the world to LAN.** The publisher used to look the publish method up **by
  name** (`publishToLan`, `openToLan`, …). A running game renames every Minecraft method to intermediary
  names (`method_24708`), so the lookup matched *nothing* and the world was never published - the mod just
  said "Auto-LAN failed". The call is now selected by **parameter shape** (a `GameType` plus a port), which
  survives every mapping change and every rename between 26.1 and 26.3.
- **Waits for the server thread.** Publishing happens on the server thread, so the bridge now waits a few
  ticks for the port to actually open instead of retrying blindly every tick.
- **Better diagnostics.** Every attempt logs its result under `[splitscreen-lan]`, including the exact
  method that was invoked, the port it returned, any exception, and - if nothing matches at all - a dump of
  the candidate methods so the problem can be fixed from a bug report alone.
- **No more dead guest windows.** If publishing fails, the join attempt stops with a message telling you to
  press Esc > Open to LAN; the mod keeps watching for that port and uses it as soon as it appears.

---

# Splitscreen LAN 0.2.0a

Second alpha. The big change is **one JAR per Minecraft version** — the same mod now runs on
**Minecraft 26.3, 26.2 and 26.1.x**.

### Multi-version support

- Builds for **26.3**, **26.2** and **26.1.x** (the 26.1.2 JAR covers every 26.1.x patch).
- HakuLib is built for the same versions, so pick the pair that matches your game.
- Nothing changes in game: same mod, same config, same features on every version.

### Fixes

- **Turning splitscreen OFF really turns it off.** Before, the right-stick camera kept rotating and
  controller input still reached the game even with the switch off. Every input path now checks the
  switch first, so OFF means OFF — guests, Auto-LAN and input all stop.
- **Auto-LAN actually works.** Opening a world now retries publishing it to LAN (up to 8 attempts),
  calls the same code path the vanilla "Open to LAN" button uses, and logs every attempt under
  `[splitscreen-lan]` in `latest.log`. If publishing fails, the mod tells you instead of launching a
  guest window that would never connect.
- **Guest windows wait for the LAN port.** A joining player's window only starts once the host world is
  really reachable (up to 6 s), so no more stuck "connecting…" windows.

### Changed

- **FerriteCore is no longer required** and is not bundled or checked for.
- **Controlify integration removed.** Splitscreen now always owns the controllers itself, so a second
  player's pad can never fight the mod for input. Do not enable Controlify's controller support
  alongside it.
- **Splitscreen now defaults to ON** on first launch and after leaving a world.

### Play

- 2 to 4 players on one PC, one borderless window per player, auto-tiled and joined into the host world
  over loopback LAN.
- Layouts: Horizontal, Vertical, 2×2 Grid, Focus Top, Focus Left — with configurable window gap.
- Per-player input: Keyboard & Mouse or any detected controller, with deadzone, look sensitivity,
  invert Y and full button remapping.
- Console-style join prompt and "please wait" banner while a guest window boots.

### Requirements

Minecraft 26.3 / 26.2 / 26.1.x · Fabric Loader 0.20.1+ · Java 25+ · Fabric API · HakuLib 0.1.1b

---

# Splitscreen LAN 0.1.0a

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
