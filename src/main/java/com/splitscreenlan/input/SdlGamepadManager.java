package com.splitscreenlan.input;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;

import java.lang.reflect.Method;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages SDL3 gamepads/controllers for Minecraft 26.3+.
 * Uses reflection against LWJGL SDL3 (org.lwjgl.sdl.SDLGamepad) so the mod remains
 * 100% crash-free across modpacks and platforms even if no controller is attached.
 */
public final class SdlGamepadManager {
    public record ConnectedGamepad(int index, int instanceId, String name) {
    }

    // Standard SDL3 Gamepad Axis / Button constants
    private static final int SDL_GAMEPAD_AXIS_LEFTX = 0;
    private static final int SDL_GAMEPAD_AXIS_LEFTY = 1;
    private static final int SDL_GAMEPAD_AXIS_RIGHTX = 2;
    private static final int SDL_GAMEPAD_AXIS_RIGHTY = 3;
    private static final int SDL_GAMEPAD_AXIS_LEFT_TRIGGER = 4;
    private static final int SDL_GAMEPAD_AXIS_RIGHT_TRIGGER = 5;

    private static final int SDL_GAMEPAD_BUTTON_SOUTH = 0; // A / Cross
    private static final int SDL_GAMEPAD_BUTTON_EAST = 1;  // B / Circle
    private static final int SDL_GAMEPAD_BUTTON_WEST = 2;  // X / Square
    private static final int SDL_GAMEPAD_BUTTON_NORTH = 3; // Y / Triangle
    private static final int SDL_GAMEPAD_BUTTON_LEFT_STICK = 7;
    private static final int SDL_GAMEPAD_BUTTON_LEFT_SHOULDER = 9;
    private static final int SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER = 10;

    private final List<ConnectedGamepad> connectedGamepads = new ArrayList<>();
    private final Map<Integer, Long> openHandles = new HashMap<>();

    private boolean initialized = false;
    private boolean sdlAvailable = false;

    private Method mGetGamepads;
    private Method mOpenGamepad;
    private Method mGetGamepadName;
    private Method mGetGamepadAxis;
    private Method mGetGamepadButton;

    public void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            Class<?> sdlGamepad = Class.forName("org.lwjgl.sdl.SDLGamepad");
            mGetGamepads = sdlGamepad.getMethod("SDL_GetGamepads");
            mOpenGamepad = sdlGamepad.getMethod("SDL_OpenGamepad", int.class);
            mGetGamepadName = sdlGamepad.getMethod("SDL_GetGamepadName", long.class);
            mGetGamepadAxis = sdlGamepad.getMethod("SDL_GetGamepadAxis", long.class, int.class);
            mGetGamepadButton = sdlGamepad.getMethod("SDL_GetGamepadButton", long.class, int.class);
            sdlAvailable = true;
        } catch (Throwable t) {
            sdlAvailable = false;
            SplitscreenLanClient.LOGGER.info("SDL3 gamepad bindings not active yet ({}); controller polling in standby.", t.getClass().getSimpleName());
        }

        refreshDevices();
        SplitscreenLanClient.LOGGER.info(
                "SDL Gamepad Manager initialized (sdlAvailable={}, detected={}).",
                sdlAvailable,
                connectedGamepads.size()
        );
    }

    /**
     * Refreshes the list of connected SDL3 controllers (supports hot-plugging).
     */
    public void refreshDevices() {
        connectedGamepads.clear();
        if (!sdlAvailable) {
            return;
        }
        try {
            IntBuffer ids = (IntBuffer) mGetGamepads.invoke(null);
            if (ids == null) {
                return;
            }
            int slot = 0;
            while (ids.hasRemaining()) {
                int instanceId = ids.get();
                long handle = openHandles.computeIfAbsent(instanceId, this::openGamepadHandle);
                String name = (handle != 0L) ? readGamepadName(handle) : ("SDL Controller #" + (slot + 1));
                connectedGamepads.add(new ConnectedGamepad(slot, instanceId, name));
                slot++;
            }
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.debug("Failed to enumerate SDL3 gamepads: {}", t.getMessage());
        }
    }

    private long openGamepadHandle(int instanceId) {
        try {
            Object res = mOpenGamepad.invoke(null, instanceId);
            return (res instanceof Long l) ? l : 0L;
        } catch (Throwable t) {
            return 0L;
        }
    }

    private String readGamepadName(long handle) {
        try {
            Object res = mGetGamepadName.invoke(null, handle);
            return (res instanceof String s && !s.isBlank()) ? s : "SDL Gamepad";
        } catch (Throwable t) {
            return "SDL Gamepad";
        }
    }

    public List<ConnectedGamepad> getConnectedGamepads() {
        return Collections.unmodifiableList(connectedGamepads);
    }

    /**
     * Applies radial deadzone scaling to a raw analog stick axis [-1.0, 1.0].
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
     * Polls the SDL3 gamepad assigned to the given player profile and writes into targetState.
     */
    public void pollForPlayer(PlayerInputProfile profile, InputState targetState) {
        if (!initialized) {
            initialize();
        }
        int deviceIndex = profile.getSdlDeviceIndex();
        if (!sdlAvailable || deviceIndex < 0 || deviceIndex >= connectedGamepads.size()) {
            targetState.clearAll();
            return;
        }

        ConnectedGamepad pad = connectedGamepads.get(deviceIndex);
        long handle = openHandles.getOrDefault(pad.instanceId(), 0L);
        if (handle == 0L) {
            targetState.clearAll();
            return;
        }

        float dz = profile.getDeadzone();
        float sens = profile.getLookSensitivity();

        float lx = applyDeadzone(readAxis(handle, SDL_GAMEPAD_AXIS_LEFTX), dz);
        float ly = applyDeadzone(readAxis(handle, SDL_GAMEPAD_AXIS_LEFTY), dz);
        float rx = applyDeadzone(readAxis(handle, SDL_GAMEPAD_AXIS_RIGHTX), dz);
        float ry = applyDeadzone(readAxis(handle, SDL_GAMEPAD_AXIS_RIGHTY), dz);

        targetState.moveStrafe = -lx;
        targetState.moveForward = -ly;
        targetState.lookDeltaX = rx * sens * 8.0f;
        targetState.lookDeltaY = (profile.isInvertY() ? -ry : ry) * sens * 8.0f;

        targetState.jump = readButton(handle, SDL_GAMEPAD_BUTTON_SOUTH);
        targetState.sneak = readButton(handle, SDL_GAMEPAD_BUTTON_EAST);
        targetState.sprint = readButton(handle, SDL_GAMEPAD_BUTTON_LEFT_STICK);
        targetState.openInventory = readButton(handle, SDL_GAMEPAD_BUTTON_NORTH);
        targetState.swapOffhand = readButton(handle, SDL_GAMEPAD_BUTTON_WEST);

        targetState.attack = readAxis(handle, SDL_GAMEPAD_AXIS_RIGHT_TRIGGER) > 0.35f;
        targetState.useItem = readAxis(handle, SDL_GAMEPAD_AXIS_LEFT_TRIGGER) > 0.35f;

        int hotbar = 0;
        if (readButton(handle, SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER)) {
            hotbar += 1;
        }
        if (readButton(handle, SDL_GAMEPAD_BUTTON_LEFT_SHOULDER)) {
            hotbar -= 1;
        }
        targetState.hotbarDelta = hotbar;
    }

    private float readAxis(long handle, int axis) {
        try {
            Object res = mGetGamepadAxis.invoke(null, handle, axis);
            if (res instanceof Short s) {
                return Math.max(-1.0f, Math.min(1.0f, s / 32767.0f));
            }
        } catch (Throwable ignored) {
        }
        return 0.0f;
    }

    private boolean readButton(long handle, int button) {
        try {
            Object res = mGetGamepadButton.invoke(null, handle, button);
            if (res instanceof Boolean b) {
                return b;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
