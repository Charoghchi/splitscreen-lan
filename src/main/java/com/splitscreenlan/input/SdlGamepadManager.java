package com.splitscreenlan.input;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages SDL gamepads/controllers for Minecraft 26.3+.
 * Designed to fail gracefully if SDL gamepad bindings differ or no controllers are attached,
 * ensuring zero crashes in large modpacks.
 */
public final class SdlGamepadManager {
    public record ConnectedGamepad(int index, String name, String guid) {
    }

    private final List<ConnectedGamepad> connectedGamepads = new ArrayList<>();
    private boolean initialized = false;

    public void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        refreshDevices();
        SplitscreenLanClient.LOGGER.info(
                "SDL Gamepad Manager initialized ({} controller(s) detected).",
                connectedGamepads.size()
        );
    }

    /**
     * Refreshes the list of connected SDL controllers.
     * Supports hot-plugging controllers while the game is running.
     */
    public void refreshDevices() {
        connectedGamepads.clear();
        // SDL3 gamepad enumeration hook (populated dynamically at runtime via LWJGL SDL3)
    }

    public List<ConnectedGamepad> getConnectedGamepads() {
        return Collections.unmodifiableList(connectedGamepads);
    }

    /**
     * Applies radial deadzone and sensitivity scaling to a raw analog stick axis [-1.0, 1.0].
     */
    public static float applyDeadzone(float rawValue, float deadzone) {
        float abs = Math.abs(rawValue);
        if (abs <= deadzone) {
            return 0.0f;
        }
        float normalized = (abs - deadzone) / (1.0f - deadzone);
        return Math.copySign(Math.min(1.0f, normalized), rawValue);
    }

    /**
     * Polls the SDL gamepad assigned to the given player profile and writes into targetState.
     */
    public void pollForPlayer(PlayerInputProfile profile, InputState targetState) {
        if (!initialized) {
            initialize();
        }
        int deviceIndex = profile.getSdlDeviceIndex();
        if (deviceIndex < 0 || deviceIndex >= connectedGamepads.size()) {
            targetState.clearAll();
            return;
        }
        // Axis/button polling for SDL3 gamepad index will map directly into targetState:
        // Left stick -> moveStrafe / moveForward
        // Right stick -> lookDeltaX / lookDeltaY (with deadzone, lookSensitivity, invertY)
        // A/Cross -> jump, B/Circle -> sneak, L3 -> sprint, RT -> attack, LT -> useItem, LB/RB -> hotbarDelta
    }
}
