package com.splitscreenlan.input;

import com.haku.hakulib.input.InputState;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Applies polled SDL3 Gamepad / Generic Joystick InputState to the active local player.
 * Operates additively so vanilla Keyboard & Mouse and other input mods work with zero conflicts.
 */
public final class GamepadInputApplier {
    private static int hotbarCooldownTicks = 0;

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

        // Actions mapped cleanly to vanilla KeyMappings only while pressed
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
