package com.splitscreenlan.input;

import com.haku.hakulib.HakuLib;
import com.haku.hakulib.input.InputState;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import com.splitscreenlan.compat.ClientGui;

/**
 * Applies polled SDL3 Gamepad / Generic Joystick InputState to this instance's assigned player slot (P1..P4).
 * Uses both KeyMapping.setDown(...) (for continuous movement/mining/holding) AND
 * KeyMapping.click(...) on rising edges (for instant actions: attack, use/place, inventory,
 * swap offhand, drop item, toggle perspective F5, and pause menu).
 */
public final class GamepadInputApplier {
    private static int hotbarCooldownTicks = 0;
    private static boolean prevPausePressed = false;
    private static boolean prevBackPressed = false;
    private static boolean prevAttackPressed = false;
    private static boolean prevUsePressed = false;
    private static boolean prevInventoryPressed = false;
    private static boolean prevSwapOffhandPressed = false;
    private static boolean prevDropPressed = false;
    private static boolean prevPerspectivePressed = false;
    private static long lastFrameNanos = 0L;

    private GamepadInputApplier() {
    }

    /**
     * Applies Right Stick camera rotation on EVERY render frame (60/120/144+ FPS)
     * using real frame delta-time so camera aiming is silky-smooth instead of 20 TPS stepped.
     */
    public static void applySmoothFrameLook(Minecraft client, InputRouter inputRouter) {
        try {
            applySmoothFrameLookUnguarded(client, inputRouter);
        } catch (Throwable t) {
            warnOnce("camera look", t);
        }
    }

    private static void applySmoothFrameLookUnguarded(Minecraft client, InputRouter inputRouter) {
        long now = System.nanoTime();
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now;
            return;
        }
        double dtSeconds = Math.min(0.05, Math.max(0.0005, (now - lastFrameNanos) / 1_000_000_000.0));
        lastFrameNanos = now;

        if (client == null || client.player == null || ClientGui.screen(client) != null) {
            return;
        }
        if (!SplitscreenLanClient.getConfig().isSplitscreenEnabled()) {
            return;
        }

        int slot = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        PlayerInputProfile profile = SplitscreenLanClient.getConfig().getProfile(slot);
        if (profile.getDeviceType() != InputDeviceType.GAMEPAD_SDL || profile.getSdlDeviceIndex() < 0) {
            return;
        }

        // Poll the pad for THIS frame: reusing the 20 TPS snapshot makes the camera step twice
        // per tick and feel blocky, no matter how small the frame delta is.
        HakuLib.getGamepadManager().pollDevice(
                profile.getSdlDeviceIndex(),
                profile.getDeadzone(),
                profile.getLookSensitivity(),
                profile.isInvertY(),
                FRAME_LOOK_STATE);

        float lookX = FRAME_LOOK_STATE.lookDeltaX;
        float lookY = FRAME_LOOK_STATE.lookDeltaY;
        if (Math.abs(lookX) > 0.0001f || Math.abs(lookY) > 0.0001f) {
            double scale = dtSeconds * 20.0 * CAMERA_GAIN;
            client.player.turn(lookX * scale, lookY * scale);
            controllerActivity = now;
        }
        if (FRAME_LOOK_STATE.jump || FRAME_LOOK_STATE.attack || FRAME_LOOK_STATE.useItem
                || FRAME_LOOK_STATE.openInventory || FRAME_LOOK_STATE.pauseMenu || FRAME_LOOK_STATE.sneak) {
            controllerActivity = now;
        }
    }

    /** Makes the camera responsive at full stick deflection (was halved when the duplicate
     *  per-tick turn was removed). */
    private static final double CAMERA_GAIN = 2.4D;

    /** Nanotime of the last controller input seen in this window (used to reveal the cursor lazily). */
    private static long controllerActivity = 0L;
    private static final InputState FRAME_LOOK_STATE = new InputState();

    public static boolean hasRecentControllerActivity(long withinNanos) {
        return controllerActivity != 0L && (System.nanoTime() - controllerActivity) < withinNanos;
    }

    public static void applyToActiveSlot(Minecraft client, InputRouter inputRouter) {
        try {
            applyToActiveSlotUnguarded(client, inputRouter);
        } catch (Throwable t) {
            warnOnce("controller input", t);
        }
    }

    private static boolean warned = false;

    private static void warnOnce(String what, Throwable t) {
        if (warned) {
            return;
        }
        warned = true;
        SplitscreenLanClient.LOGGER.warn(
                "Splitscreen LAN {} is unsupported on this Minecraft version and has been disabled: {}",
                what, t.toString());
    }

    private static void applyToActiveSlotUnguarded(Minecraft client, InputRouter inputRouter) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (!config.isSplitscreenEnabled()) {
            return;
        }
        if (client.options.pauseOnLostFocus) {
            client.options.pauseOnLostFocus = false;
        }
        // Prevent unfocused splitscreen window from dropping FPS (lagging)
        disableUnfocusedFpsThrottle(client);

        int slot = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        PlayerInputProfile profile = config.getProfile(slot);
        if (profile.getDeviceType() != InputDeviceType.GAMEPAD_SDL) {
            return;
        }

        InputState state = inputRouter.getState(slot);

        // Any open GUI: the controller drives the virtual mouse (right stick + A/X/LB/RB/L3)
        // and B/Circle or Start/Options closes the screen. No physical mouse is required.
        if (ClientGui.screen(client) != null) {
            GuiCursorController.tickFallback(client);

            boolean closeNow = (state.pauseMenu && !prevPausePressed) || (state.sneak && !prevBackPressed);
            prevPausePressed = state.pauseMenu;
            prevBackPressed = state.sneak;
            prevAttackPressed = state.attack;
            prevUsePressed = state.useItem;
            prevInventoryPressed = state.openInventory;
            prevSwapOffhandPressed = state.swapOffhand;
            prevDropPressed = state.dropItem;
            prevPerspectivePressed = state.togglePerspective;
            if (closeNow && client.player != null) {
                ClientGui.screen(client).onClose();
            }
            return;
        }

        LocalPlayer player = client.player;
        if (player == null) {
            prevPausePressed = state.pauseMenu;
            prevBackPressed = state.sneak;
            return;
        }

        // Open Pause menu on Start/Options edge
        if (state.pauseMenu && !prevPausePressed) {
            client.pauseGame(false);
        }
        prevPausePressed = state.pauseMenu;
        prevBackPressed = state.sneak;

        // Camera look is applied every render frame in applySmoothFrameLook(); turning here as
        // well made the view slow and blocky (once per tick on top of the smooth pass).

        // Hotbar cycling (LB / RB) with small debounce so one press moves 1 slot
        if (hotbarCooldownTicks > 0) {
            hotbarCooldownTicks--;
        }
        if (state.hotbarDelta != 0 && hotbarCooldownTicks == 0) {
            int current = player.getInventory().getSelectedSlot();
            int next = Math.floorMod(current + state.hotbarDelta, 9);
            player.getInventory().setSelectedSlot(next);
            hotbarCooldownTicks = 4;
        }

        // Continuous movement & hold bindings
        client.options.keyUp.setDown(state.moveForward > 0.2f);
        client.options.keyDown.setDown(state.moveForward < -0.2f);
        client.options.keyLeft.setDown(state.moveStrafe > 0.2f);
        client.options.keyRight.setDown(state.moveStrafe < -0.2f);
        client.options.keyJump.setDown(state.jump);
        client.options.keyShift.setDown(state.sneak);
        client.options.keySprint.setDown(state.sprint);
        client.options.keyAttack.setDown(state.attack);
        client.options.keyUse.setDown(state.useItem);

        // Rising-edge clicks so Minecraft's consumeClick() triggers immediately for all actions
        if (state.attack && !prevAttackPressed) {
            KeyMapping.click(client.options.keyAttack.getDefaultKey());
        }
        // Block mining is left entirely to vanilla (keyAttack is held down above): calling
        // continueDestroyBlock() here as well made mining twice as fast and killed the hand swing.
        if (state.useItem && !prevUsePressed) {
            KeyMapping.click(client.options.keyUse.getDefaultKey());
        }
        if (state.openInventory && !prevInventoryPressed) {
            KeyMapping.click(client.options.keyInventory.getDefaultKey());
        }
        if (state.swapOffhand && !prevSwapOffhandPressed) {
            KeyMapping.click(client.options.keySwapOffhand.getDefaultKey());
        }
        if (state.dropItem && !prevDropPressed) {
            KeyMapping.click(client.options.keyDrop.getDefaultKey());
        }
        if (state.togglePerspective && !prevPerspectivePressed) {
            KeyMapping.click(client.options.keyTogglePerspective.getDefaultKey());
        }

        prevAttackPressed = state.attack;
        prevUsePressed = state.useItem;
        prevInventoryPressed = state.openInventory;
        prevSwapOffhandPressed = state.swapOffhand;
        prevDropPressed = state.dropItem;
        prevPerspectivePressed = state.togglePerspective;
    }

    // --- Version-safe lookups -------------------------------------------------------------
    // A running game renames every Minecraft member to intermediary names (method_xxxx /
    // field_xxxx), so nothing here may depend on a readable name: members are picked by shape
    // and cached once.

    private static boolean miningResolved = false;
    private static java.lang.reflect.Field hitResultField;
    private static java.lang.reflect.Field gameModeField;
    private static java.lang.reflect.Method continueDestroyBlockMethod;

    private static boolean tryContinueDestroyBlock(Minecraft client) {
        resolveMining();
        if (hitResultField == null || gameModeField == null || continueDestroyBlockMethod == null) {
            return false;
        }
        try {
            Object hitResult = hitResultField.get(client);
            if (!(hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
                return false;
            }
            Object gameMode = gameModeField.get(client);
            if (gameMode == null) {
                return false;
            }
            Object res = continueDestroyBlockMethod.invoke(gameMode, bhr.getBlockPos(), bhr.getDirection());
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static synchronized void resolveMining() {
        if (miningResolved) {
            return;
        }
        miningResolved = true;
        try {
            for (java.lang.reflect.Field field : Minecraft.class.getDeclaredFields()) {
                Class<?> type = field.getType();
                if (hitResultField == null && HitResult.class.isAssignableFrom(type)) {
                    field.setAccessible(true);
                    hitResultField = field;
                    continue;
                }
                if (gameModeField == null) {
                    java.lang.reflect.Method m = findBlockBreak(type);
                    if (m != null) {
                        field.setAccessible(true);
                        gameModeField = field;
                        continueDestroyBlockMethod = m;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        SplitscreenLanClient.LOGGER.info(
                "Mining while the window is unfocused: hitResult={}, gameMode={}, method={}",
                hitResultField != null, gameModeField != null, continueDestroyBlockMethod != null);
    }

    /** Finds a {@code (BlockPos, Direction) -> boolean} method on the given type, whatever its name. */
    private static java.lang.reflect.Method findBlockBreak(Class<?> owner) {
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 2
                        && p[0].isAssignableFrom(BlockPos.class)
                        && p[1] == Direction.class
                        && m.getReturnType() == boolean.class) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        return null;
    }

    private static boolean fpsResolved = false;
    private static java.lang.reflect.Field fpsField;
    private static java.lang.reflect.Method fpsGet;
    private static java.lang.reflect.Method fpsSet;
    private static Object fpsMinimized;

    private static void disableUnfocusedFpsThrottle(Minecraft client) {
        if (client.options == null) {
            return;
        }
        resolveFps(client);
        try {
            Object holder = fpsField != null ? fpsField.get(client.options) : null;
            Object current = (fpsGet != null && holder != null)
                    ? fpsGet.invoke(holder)
                    : holder;
            if (current instanceof Enum<?> e && "MINIMIZED".equals(e.name())) {
                return;
            }
            if (fpsSet != null && holder != null && fpsMinimized != null) {
                fpsSet.invoke(holder, fpsMinimized);
            } else if (fpsField != null && fpsMinimized != null && fpsGet == null) {
                fpsField.set(client.options, fpsMinimized);
            }
        } catch (Throwable ignored) {
        }
    }

    private static synchronized void resolveFps(Minecraft client) {
        if (fpsResolved) {
            return;
        }
        fpsResolved = true;
        try {
            Class<?> optionsType = client.options.getClass();
            for (java.lang.reflect.Field field : optionsType.getDeclaredFields()) {
                Class<?> type = field.getType();
                Object direct = findEnumConstant(type, "MINIMIZED");
                if (direct != null) {
                    field.setAccessible(true);
                    fpsField = field;
                    fpsMinimized = direct;
                    return;
                }
                for (java.lang.reflect.Method getter : type.getDeclaredMethods()) {
                    if (getter.getParameterCount() != 0 || !getter.getReturnType().isEnum()) {
                        continue;
                    }
                    Object constant = findEnumConstant(getter.getReturnType(), "MINIMIZED");
                    if (constant == null) {
                        continue;
                    }
                    java.lang.reflect.Method setter = null;
                    for (java.lang.reflect.Method candidate : type.getDeclaredMethods()) {
                        if (candidate.getParameterCount() == 1
                                && candidate.getParameterTypes()[0] == getter.getReturnType()) {
                            setter = candidate;
                            break;
                        }
                    }
                    if (setter != null) {
                        field.setAccessible(true);
                        getter.setAccessible(true);
                        setter.setAccessible(true);
                        fpsField = field;
                        fpsGet = getter;
                        fpsSet = setter;
                        fpsMinimized = constant;
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object findEnumConstant(Class<?> type, String name) {
        if (type == null || !type.isEnum()) {
            return null;
        }
        for (Object constant : type.getEnumConstants()) {
            if (constant instanceof Enum<?> e && name.equals(e.name())) {
                return constant;
            }
        }
        return null;
    }
}
