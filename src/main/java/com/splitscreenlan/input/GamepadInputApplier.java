package com.splitscreenlan.input;

import com.haku.hakulib.input.InputState;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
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
        if (profile.getDeviceType() != InputDeviceType.GAMEPAD_SDL) {
            return;
        }

        InputState state = inputRouter.getState(slot);
        if (Math.abs(state.lookDeltaX) > 0.0001f || Math.abs(state.lookDeltaY) > 0.0001f) {
            // Scale 20 TPS look delta smoothly across actual frame delta-time (20.0 * dtSeconds)
            double scale = dtSeconds * 20.0;
            client.player.turn(state.lookDeltaX * scale, state.lookDeltaY * scale);
        }
    }

    public static void applyToActiveSlot(Minecraft client, InputRouter inputRouter) {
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

        // Camera look (Right Stick)
        if (Math.abs(state.lookDeltaX) > 0.001f || Math.abs(state.lookDeltaY) > 0.001f) {
            player.turn(state.lookDeltaX, state.lookDeltaY);
        }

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
        // Continuous block mining even when this split-screen window is unfocused (mouse not grabbed)
        if (state.attack) {
            tryContinueDestroyBlock(client);
        }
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

    private static boolean tryContinueDestroyBlock(Minecraft client) {
        try {
            Object hitResult = Minecraft.class.getField("hitResult").get(client);
            if (!(hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
                return false;
            }
            Object gm = Minecraft.class.getField("gameMode").get(client);
            if (gm == null) {
                return false;
            }
            var m = gm.getClass().getMethod("continueDestroyBlock", bhr.getBlockPos().getClass(), bhr.getDirection().getClass());
            Object res = m.invoke(gm, bhr.getBlockPos(), bhr.getDirection());
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void disableUnfocusedFpsThrottle(Minecraft client) {
        try {
            Object opt = client.options.getClass().getMethod("inactivityFpsLimit").invoke(client.options);
            Object current = opt.getClass().getMethod("get").invoke(opt);
            if (current instanceof Enum<?> e && !"MINIMIZED".equals(e.name())) {
                for (Object constant : e.getDeclaringClass().getEnumConstants()) {
                    if ("MINIMIZED".equals(((Enum<?>) constant).name())) {
                        opt.getClass().getMethod("set", Object.class).invoke(opt, constant);
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
