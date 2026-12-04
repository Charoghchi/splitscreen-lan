package com.splitscreenlan.input;

import com.haku.hakulib.input.InputState;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Applies polled SDL3 Gamepad / Generic Joystick InputState to this instance's assigned player slot (P1..P4).
 * Supports background controller input (disables pauseOnLostFocus while split-screen is active)
 * so P1 (Keyboard/Mouse) and P2..P4 (Controllers) can play simultaneously.
 */
public final class GamepadInputApplier {
    private static int hotbarCooldownTicks = 0;

    private GamepadInputApplier() {
    }

    public static void applyToActiveSlot(Minecraft client, InputRouter inputRouter) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (config.isSplitscreenEnabled() && client.options.pauseOnLostFocus) {
            client.options.pauseOnLostFocus = false;
        }

        LocalPlayer player = client.player;
        if (player == null || client.gui.screen() != null) {
            return;
        }

        int slot = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        // If Controlify is installed, yield P1's controller to Controlify to avoid double input
        if (slot == 0 && FabricLoader.getInstance().isModLoaded("controlify")) {
            return;
        }
        PlayerInputProfile profile = config.getProfile(slot);
        if (profile.getDeviceType() != InputDeviceType.GAMEPAD_SDL) {
            return;
        }

        InputState state = inputRouter.getState(slot);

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

        // Actions mapped cleanly to vanilla KeyMappings
        client.options.keyUp.setDown(state.moveForward > 0.2f);
        client.options.keyDown.setDown(state.moveForward < -0.2f);
        client.options.keyLeft.setDown(state.moveStrafe > 0.2f);
        client.options.keyRight.setDown(state.moveStrafe < -0.2f);
        client.options.keyJump.setDown(state.jump);
        client.options.keyShift.setDown(state.sneak);
        client.options.keySprint.setDown(state.sprint);
        client.options.keyAttack.setDown(state.attack);
        client.options.keyUse.setDown(state.useItem);
    }
}
