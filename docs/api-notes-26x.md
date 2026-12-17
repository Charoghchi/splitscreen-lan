# Notes on the Minecraft 26.x APIs, learned the hard way

These are facts confirmed by a green build in this repository, not guesses. Every one of them cost
at least one red CI run. If you are starting a 26.x Fabric mod, read this first and skip the pain.

## Item and creative tab registration

```java
Registry.register(BuiltInRegistries.ITEM,
        Identifier.fromNamespaceAndPath("modid", "name"),
        new Item(new Item.Settings()));

FabricItemGroup.builder()
        .icon(() -> new ItemStack(SOME_ITEM))
        .displayName(Component.translatable("itemGroup.modid.main"))
        .entries((context, entries) -> entries.accept(SOME_ITEM))
        .build();
```

- `Identifier.fromNamespaceAndPath(namespace, path)` is the real factory. `Identifier.of(...)` is gone.
- `Registry.register` on `BuiltInRegistries.ITEM` / `.CREATIVE_MODE_TAB` during `ModInitializer` works.

## Text components

- `Component.withStyle(...)` returns **`Component`**, not `MutableComponent`. So `.append(...)` is not
  available on the result. Either colour the whole literal, or build the pieces separately.
- The old `TextColor`-style chaining still exists, but the type of the chain is not mutable.

## The publish-to-LAN call moved

- `IntegratedServer.publishServer(...)` no longer takes `(GameType, boolean, int)`. The first
  parameter is a **`MultiplayerScope`** enum in 26.x.
- Because the enum constants are not stable across 26.1 / 26.2 / 26.3, resolve the method at runtime
  and fill the enum argument with the most permissive constant. See
  `src/main/java/com/splitscreenlan/session/LanSplitscreenBridge.java`.
- Publishing mutates server state: run it through `server.execute(...)`, never on the client thread,
  and read `isPublished()` / `getPort()` back on a later tick.

## Sound options are Double

- `Options.getSoundSourceOptionInstance(SoundSource.MUSIC)` returns **`OptionInstance<Double>`**.
  Writing `OptionInstance<Float>` fails to compile.
- Setting it in memory does not touch `options.txt` unless the game saves options, so a temporary
  mute should be restored on `ClientLifecycleEvents.CLIENT_STOPPING`.

## Windowing (HakuLib)

- `SDL_GetDisplayUsableBounds` **excludes the taskbar**. Tiling against it leaves a bare strip at the
  bottom of the screen. Use `SDL_GetDisplayBounds` for full-screen tiling, and keep usable bounds as
  a fallback.
- Borderless windows only cover the taskbar when `SDL_SetWindowAlwaysOnTop(handle, true)` is set.
- SDL3 is reached reflectively (`org.lwjgl.sdl.SDLVideo`); `SDL_Rect` is allocated with `calloc()` and
  released with `free()`.

## Build and CI

- Loom `1.19.7`, Gradle `9.9.3`, JDK 25, Fabric loader `0.20.1`.
- With Loom 1.19 the dependencies are plain `implementation`, not `modImplementation` — 26.x ships
  unobfuscated, so there is no remap step to worry about for the API surface.
- Fabric API versions that resolve: `0.169.0+26.3`, `0.161.1+26.2`, `0.155.4+26.1.2`.
- One source, three compile targets. The shipping jar is produced once by the `bundle` job.
- Job logs are painful to read from a sandbox; the compiler errors are available as check-run
  annotations:

```bash
gh api "repos/OWNER/REPO/actions/runs/<run>/jobs" --jq '.jobs[] | select(.conclusion=="failure") | .id'
gh api "repos/OWNER/REPO/check-runs/<job>/annotations" --jq '.[] | "\(.path):\(.start_line) :: \(.message)"'
```

## Things that waste time

- Name-based reflective lookups on Minecraft classes: do not do it.
- Pure `ellipse` drawing primitive in ImageMagick 6 without the five-argument form: rejected.
- Assuming a method's return type: let the compiler tell you, one red run is cheaper than an hour of
  reasoning.
