package com.splitscreenlan.input;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Applies polled SDL3 Gamepad InputState to the active local player.
 * Operates additively on camera rotation and movement so vanilla Keyboard & Mouse
 * and other input mods continue working with zero conflicts.
 */
public final class GamepadInputApplier {
    private GamepadInputApplier() {
    }

    public static void applyToPrimaryPlayer(Minecraft client, InputRouter inputRouter) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        LocalPlayer player = client.player;
        if (player == null || client.gui.screen() != null) {
            return;
        }

        PlayerInputProfile primaryProfile = config.getProfile(0);
        if (primaryProfile.getDeviceType() != InputDeviceType.GAMEPAD_SDL) {
            return;
        }

        InputState state = inputRouter.getState(0);
        if (Math.abs(state.lookDeltaX) > 0.001f || Math.abs(state.lookDeltaY) > 0.001f) {
            player.turn(state.lookDeltaX, state.lookDeltaY);
        }

        if (state.hotbarDelta != 0) {
            int current = player.getInventory().getSelectedSlot();
            int next = Math.floorMod(current + state.hotbarDelta, 9);
            player.getInventory().setSelectedSlot(next);
        }
    }
}
