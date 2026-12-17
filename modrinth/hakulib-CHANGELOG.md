# HakuLib 0.1.1b — first official release

HakuLib is the shared core that was hiding inside **Splitscreen LAN**: everything that is not
split-screen specific now lives in one small library, so every mod by Haku talks to SDL3 the same
way instead of re-inventing it.

Client only · **no Mixins** · MIT · one jar for Minecraft **26.1.x, 26.2 and 26.3**.

### Universal controller support (SDL3)

- **Every pad, one API.** Standard gamepads (Xbox 360/One/Series, DualShock 4, DualSense, Switch Pro,
  Steam Deck, 8BitDo, Logitech) through `SDLGamepad`, and generic / DirectInput joysticks and USB
  adapters through an automatic `SDLJoystick` fallback.
- **Background input.** `SDL_JOYSTICK_ALLOW_BACKGROUND_EVENTS=1` is set at startup, so a window that
  does not have focus still receives controller input - the thing split-screen lives and dies by.
- **Normalized snapshots.** `InputState` hands a mod sticks, triggers and all sixteen buttons in one
  plain object, with a deadzone and a smooth quadratic look curve applied, so no mod has to touch
  SDL, LWJGL or a single native call.
- **Raw button access.** `isButtonPressed(device, button)` exposes the real button index, which is
  what per-player remapping screens are built on.
- **Only real devices.** The device list is refreshed on demand and never contains placeholders, so
  config screens only ever display pads that are actually plugged in.

### Window layout (SDL3)

- **Borderless tiling in pixels.** Position, size, borderless, non-resizable and always-on-top can be
  set on any SDL3 window handle, which is how split-screen windows snap together without a seam.
- **Display bounds.** Usable desktop bounds (minus taskbar and panel) are queried so layouts never
  hide under it.
- **Never fatal.** Everything goes through reflection against `org.lwjgl.sdl`, so a build without a
  given function degrades to "no window styling" instead of crashing the game.

### Cursor control (new in 0.1.1b)

- **Hide / restore the hardware pointer** for the whole process (`SDL_HideCursor` / `SDL_ShowCursor`,
  with the SDL2 signature as a fallback), so a mod can draw its own cursor without the system arrow
  sitting on top of it. Reports whether the API exists at all, so a mod can fall back gracefully.

### Config and viewport helpers

- **`JsonConfigStore<T>`** - pretty-printed JSON in `config/`, a default factory, an optional
  post-load normalizer for older config files, and a `save()` that never throws into the game.
- **`ViewportRect`** - an immutable pixel rectangle with aspect-ratio helpers, used for split-screen
  layouts but generic enough for any HUD or viewport work.

### Requirements

| | |
|---|---|
| Minecraft | **26.1.x**, **26.2**, **26.3** - one jar for all of them |
| Loader | Fabric Loader **0.20.1+** |
| Java | **25+** |
| Required | [Fabric API](https://modrinth.com/mod/fabric-api) |
| Environment | client only |
| License | MIT |

HakuLib is a **library**: it does nothing on its own and does not need to be installed unless another
mod asks for it. It is a hard dependency of
[Splitscreen LAN](https://modrinth.com/mod/splitscreen) `0.3.0a` and newer.
