package com.splitscreenlan.input;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;

import java.lang.reflect.Method;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Universal SDL3 controller manager for Minecraft 26.3+.
 * Supports BOTH standard SDL3 Gamepads (Xbox, PlayStation DualShock/DualSense, Nintendo Switch,
 * Steam, 8BitDo, Logitech, etc.) AND generic/DirectInput USB/Bluetooth Joysticks via SDLJoystick fallback.
 * Uses safe reflection against LWJGL SDL3 so it never crashes on any platform or modpack.
 */
public final class SdlGamepadManager {
    public record ConnectedGamepad(int index, int instanceId, String name, boolean isStandardGamepad) {
    }

    // SDL3 subsystem init flags
    private static final int SDL_INIT_JOYSTICK = 0x00000200;
    private static final int SDL_INIT_GAMEPAD = 0x00002000;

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
    private final Map<Integer, Long> openGamepadHandles = new HashMap<>();
    private final Map<Integer, Long> openJoystickHandles = new HashMap<>();

    private boolean initialized = false;
    private boolean sdlGamepadAvailable = false;
    private boolean sdlJoystickAvailable = false;

    // SDLGamepad reflection handles
    private Method mGetGamepads;
    private Method mOpenGamepad;
    private Method mGetGamepadName;
    private Method mGetGamepadAxis;
    private Method mGetGamepadButton;
    private Method mUpdateGamepads;

    // SDLJoystick reflection handles (for generic / DirectInput / non-standard controllers)
    private Method mGetJoysticks;
    private Method mOpenJoystick;
    private Method mGetJoystickName;
    private Method mGetJoystickAxis;
    private Method mGetJoystickButton;
    private Method mUpdateJoysticks;

    public void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;

        // Ensure SDL3 Gamepad & Joystick subsystems are initialized
        try {
            Class<?> sdlInit = Class.forName("org.lwjgl.sdl.SDLInit");
            Method mInitSubSystem = sdlInit.getMethod("SDL_InitSubSystem", int.class);
            mInitSubSystem.invoke(null, SDL_INIT_JOYSTICK | SDL_INIT_GAMEPAD);
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.debug("SDL_InitSubSystem skipped: {}", t.getClass().getSimpleName());
        }

        // Bind SDLGamepad (Xbox, PlayStation, Switch, 8BitDo, etc.)
        try {
            Class<?> sdlGamepad = Class.forName("org.lwjgl.sdl.SDLGamepad");
            mGetGamepads = sdlGamepad.getMethod("SDL_GetGamepads");
            mOpenGamepad = sdlGamepad.getMethod("SDL_OpenGamepad", int.class);
            mGetGamepadName = sdlGamepad.getMethod("SDL_GetGamepadName", long.class);
            mGetGamepadAxis = sdlGamepad.getMethod("SDL_GetGamepadAxis", long.class, int.class);
            mGetGamepadButton = sdlGamepad.getMethod("SDL_GetGamepadButton", long.class, int.class);
            mUpdateGamepads = sdlGamepad.getMethod("SDL_UpdateGamepads");
            sdlGamepadAvailable = true;
        } catch (Throwable t) {
            sdlGamepadAvailable = false;
            SplitscreenLanClient.LOGGER.debug("SDLGamepad bindings unavailable: {}", t.getClass().getSimpleName());
        }

        // Bind SDLJoystick (generic USB, DirectInput, PS2/PS3 adapters, arcade sticks)
        try {
            Class<?> sdlJoystick = Class.forName("org.lwjgl.sdl.SDLJoystick");
            mGetJoysticks = sdlJoystick.getMethod("SDL_GetJoysticks");
            mOpenJoystick = sdlJoystick.getMethod("SDL_OpenJoystick", int.class);
            mGetJoystickName = sdlJoystick.getMethod("SDL_GetJoystickName", long.class);
            mGetJoystickAxis = sdlJoystick.getMethod("SDL_GetJoystickAxis", long.class, int.class);
            mGetJoystickButton = sdlJoystick.getMethod("SDL_GetJoystickButton", long.class, int.class);
            mUpdateJoysticks = sdlJoystick.getMethod("SDL_UpdateJoysticks");
            sdlJoystickAvailable = true;
        } catch (Throwable t) {
            sdlJoystickAvailable = false;
            SplitscreenLanClient.LOGGER.debug("SDLJoystick bindings unavailable: {}", t.getClass().getSimpleName());
        }

        refreshDevices();
        SplitscreenLanClient.LOGGER.info(
                "Universal SDL3 Controller Manager ready (gamepad={}, joystick={}, detected={}).",
                sdlGamepadAvailable,
                sdlJoystickAvailable,
                connectedGamepads.size()
        );
    }

    /**
     * Refreshes the list of ALL connected controllers (standard SDL3 gamepads + generic joysticks).
     */
    public void refreshDevices() {
        connectedGamepads.clear();
        Set<Integer> seenInstanceIds = new HashSet<>();
        int slot = 0;

        // 1. Standard SDL3 Gamepads
        if (sdlGamepadAvailable) {
            try {
                mUpdateGamepads.invoke(null);
                IntBuffer ids = (IntBuffer) mGetGamepads.invoke(null);
                if (ids != null) {
                    while (ids.hasRemaining()) {
                        int instanceId = ids.get();
                        seenInstanceIds.add(instanceId);
                        long handle = openGamepadHandles.computeIfAbsent(instanceId, this::openGamepadHandle);
                        String name = (handle != 0L) ? readGamepadName(handle) : ("Controller #" + (slot + 1));
                        connectedGamepads.add(new ConnectedGamepad(slot, instanceId, name, true));
                        slot++;
                    }
                }
            } catch (Throwable t) {
                SplitscreenLanClient.LOGGER.debug("SDLGamepad enumeration error: {}", t.getMessage());
            }
        }

        // 2. Generic / Non-Standard Joysticks not already claimed by SDLGamepad
        if (sdlJoystickAvailable) {
            try {
                mUpdateJoysticks.invoke(null);
                IntBuffer ids = (IntBuffer) mGetJoysticks.invoke(null);
                if (ids != null) {
                    while (ids.hasRemaining()) {
                        int instanceId = ids.get();
                        if (seenInstanceIds.contains(instanceId)) {
                            continue;
                        }
                        seenInstanceIds.add(instanceId);
                        long handle = openJoystickHandles.computeIfAbsent(instanceId, this::openJoystickHandle);
                        String name = (handle != 0L) ? readJoystickName(handle) : ("Generic Joystick #" + (slot + 1));
                        connectedGamepads.add(new ConnectedGamepad(slot, instanceId, name, false));
                        slot++;
                    }
                }
            } catch (Throwable t) {
                SplitscreenLanClient.LOGGER.debug("SDLJoystick enumeration error: {}", t.getMessage());
            }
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

    private long openJoystickHandle(int instanceId) {
        try {
            Object res = mOpenJoystick.invoke(null, instanceId);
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

    private String readJoystickName(long handle) {
        try {
            Object res = mGetJoystickName.invoke(null, handle);
            return (res instanceof String s && !s.isBlank()) ? s : "Generic Controller";
        } catch (Throwable t) {
            return "Generic Controller";
        }
    }

    public List<ConnectedGamepad> getConnectedGamepads() {
        return Collections.unmodifiableList(connectedGamepads);
    }

    public static float applyDeadzone(float rawValue, float deadzone) {
        float abs = Math.abs(rawValue);
        if (abs <= deadzone) {
            return 0.0f;
        }
        float normalized = (abs - deadzone) / (1.0f - deadzone);
        return Math.copySign(Math.min(1.0f, normalized), rawValue);
    }

    /**
     * Polls the controller (standard gamepad or generic joystick) assigned to the player profile.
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

        ConnectedGamepad pad = connectedGamepads.get(deviceIndex);
        if (pad.isStandardGamepad()) {
            pollStandardGamepad(pad, profile, targetState);
        } else {
            pollGenericJoystick(pad, profile, targetState);
        }
    }

    private void pollStandardGamepad(ConnectedGamepad pad, PlayerInputProfile profile, InputState targetState) {
        long handle = openGamepadHandles.getOrDefault(pad.instanceId(), 0L);
        if (handle == 0L) {
            targetState.clearAll();
            return;
        }

        float dz = profile.getDeadzone();
        float sens = profile.getLookSensitivity();

        float lx = applyDeadzone(readGamepadAxis(handle, SDL_GAMEPAD_AXIS_LEFTX), dz);
        float ly = applyDeadzone(readGamepadAxis(handle, SDL_GAMEPAD_AXIS_LEFTY), dz);
        float rx = applyDeadzone(readGamepadAxis(handle, SDL_GAMEPAD_AXIS_RIGHTX), dz);
        float ry = applyDeadzone(readGamepadAxis(handle, SDL_GAMEPAD_AXIS_RIGHTY), dz);

        targetState.moveStrafe = -lx;
        targetState.moveForward = -ly;
        targetState.lookDeltaX = rx * sens * 8.0f;
        targetState.lookDeltaY = (profile.isInvertY() ? -ry : ry) * sens * 8.0f;

        targetState.jump = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_SOUTH);
        targetState.sneak = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_EAST);
        targetState.sprint = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_LEFT_STICK);
        targetState.openInventory = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_NORTH);
        targetState.swapOffhand = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_WEST);

        targetState.attack = readGamepadAxis(handle, SDL_GAMEPAD_AXIS_RIGHT_TRIGGER) > 0.35f;
        targetState.useItem = readGamepadAxis(handle, SDL_GAMEPAD_AXIS_LEFT_TRIGGER) > 0.35f;

        int hotbar = 0;
        if (readGamepadButton(handle, SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER)) {
            hotbar += 1;
        }
        if (readGamepadButton(handle, SDL_GAMEPAD_BUTTON_LEFT_SHOULDER)) {
            hotbar -= 1;
        }
        targetState.hotbarDelta = hotbar;
    }

    private void pollGenericJoystick(ConnectedGamepad pad, PlayerInputProfile profile, InputState targetState) {
        long handle = openJoystickHandles.getOrDefault(pad.instanceId(), 0L);
        if (handle == 0L) {
            targetState.clearAll();
            return;
        }

        float dz = profile.getDeadzone();
        float sens = profile.getLookSensitivity();

        // Standard DirectInput / Generic USB layout: axes 0,1 = Left Stick, axes 2,3 = Right Stick
        float lx = applyDeadzone(readJoystickAxis(handle, 0), dz);
        float ly = applyDeadzone(readJoystickAxis(handle, 1), dz);
        float rx = applyDeadzone(readJoystickAxis(handle, 2), dz);
        float ry = applyDeadzone(readJoystickAxis(handle, 3), dz);

        targetState.moveStrafe = -lx;
        targetState.moveForward = -ly;
        targetState.lookDeltaX = rx * sens * 8.0f;
        targetState.lookDeltaY = (profile.isInvertY() ? -ry : ry) * sens * 8.0f;

        // Generic button mapping (0=Jump, 1=Sneak, 2=Swap, 3=Inventory, 4=LB, 5=RB, 6=Use, 7=Attack, 10=Sprint)
        targetState.jump = readJoystickButton(handle, 0);
        targetState.sneak = readJoystickButton(handle, 1);
        targetState.swapOffhand = readJoystickButton(handle, 2);
        targetState.openInventory = readJoystickButton(handle, 3);
        targetState.useItem = readJoystickButton(handle, 6);
        targetState.attack = readJoystickButton(handle, 7);
        targetState.sprint = readJoystickButton(handle, 10);

        int hotbar = 0;
        if (readJoystickButton(handle, 5)) {
            hotbar += 1;
        }
        if (readJoystickButton(handle, 4)) {
            hotbar -= 1;
        }
        targetState.hotbarDelta = hotbar;
    }

    private float readGamepadAxis(long handle, int axis) {
        try {
            Object res = mGetGamepadAxis.invoke(null, handle, axis);
            if (res instanceof Short s) {
                return Math.max(-1.0f, Math.min(1.0f, s / 32767.0f));
            }
        } catch (Throwable ignored) {
        }
        return 0.0f;
    }

    private boolean readGamepadButton(long handle, int button) {
        try {
            Object res = mGetGamepadButton.invoke(null, handle, button);
            if (res instanceof Boolean b) {
                return b;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private float readJoystickAxis(long handle, int axis) {
        try {
            Object res = mGetJoystickAxis.invoke(null, handle, axis);
            if (res instanceof Short s) {
                return Math.max(-1.0f, Math.min(1.0f, s / 32767.0f));
            }
        } catch (Throwable ignored) {
        }
        return 0.0f;
    }

    private boolean readJoystickButton(long handle, int button) {
        try {
            Object res = mGetJoystickButton.invoke(null, handle, button);
            if (res instanceof Boolean b) {
                return b;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
