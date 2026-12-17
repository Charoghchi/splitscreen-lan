package com.haku.hakulib.input;

import com.haku.hakulib.HakuLib;

import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Universal SDL3 controller manager in HakuLib for Minecraft 26.3+.
 * Supports BOTH standard SDL3 Gamepads (Xbox, PlayStation DualShock/DualSense, Nintendo Switch,
 * Steam, 8BitDo, Logitech, etc.) AND generic/DirectInput USB/Bluetooth Joysticks via SDLJoystick fallback.
 */
public final class SdlGamepadManager {
    public record ConnectedGamepad(int index, int instanceId, String name, boolean isStandardGamepad) {
    }

    private static final int SDL_INIT_JOYSTICK = 0x00000200;
    private static final int SDL_INIT_GAMEPAD = 0x00002000;

    private static final int SDL_GAMEPAD_AXIS_LEFTX = 0;
    private static final int SDL_GAMEPAD_AXIS_LEFTY = 1;
    private static final int SDL_GAMEPAD_AXIS_RIGHTX = 2;
    private static final int SDL_GAMEPAD_AXIS_RIGHTY = 3;
    private static final int SDL_GAMEPAD_AXIS_LEFT_TRIGGER = 4;
    private static final int SDL_GAMEPAD_AXIS_RIGHT_TRIGGER = 5;

    private static final int SDL_GAMEPAD_BUTTON_SOUTH = 0;
    private static final int SDL_GAMEPAD_BUTTON_EAST = 1;
    private static final int SDL_GAMEPAD_BUTTON_WEST = 2;
    private static final int SDL_GAMEPAD_BUTTON_NORTH = 3;
    private static final int SDL_GAMEPAD_BUTTON_START = 6;
    private static final int SDL_GAMEPAD_BUTTON_LEFT_STICK = 7;
    private static final int SDL_GAMEPAD_BUTTON_LEFT_SHOULDER = 9;
    private static final int SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER = 10;
    private static final int SDL_GAMEPAD_BUTTON_DPAD_UP = 11;
    private static final int SDL_GAMEPAD_BUTTON_DPAD_DOWN = 12;
    private static final int SDL_GAMEPAD_BUTTON_DPAD_LEFT = 13;

    private final List<ConnectedGamepad> connectedGamepads = new ArrayList<>();
    private final Map<Integer, Long> openGamepadHandles = new HashMap<>();
    private final Map<Integer, Long> openJoystickHandles = new HashMap<>();

    private boolean initialized = false;
    private boolean sdlGamepadAvailable = false;
    private boolean sdlJoystickAvailable = false;

    private Method mGetGamepads;
    private Method mOpenGamepad;
    private Method mGetGamepadName;
    private Method mGetGamepadAxis;
    private Method mGetGamepadButton;
    private Method mUpdateGamepads;

    private boolean glfwAvailable = false;
    private boolean usingGlfw = false;
    private Method mGlfwJoystickPresent;
    private Method mGlfwJoystickIsGamepad;
    private Method mGlfwGetGamepadName;
    private Method mGlfwGetJoystickName;
    private Method mGlfwGetJoystickAxes;
    private Method mGlfwGetJoystickButtons;

    /** SDL button index -> GLFW joystick button index (same physical button, different numbering). */
    private static final int[] SDL_TO_GLFW = {0, 1, 2, 3, 6, 8, 7, 9, 10, 4, 5, 11, 12, 13, 14};
    /** GLFW joystick button index -> SDL button index. */
    private static final int[] GLFW_TO_SDL = {0, 1, 2, 3, 9, 10, 4, 6, 5, 7, 8, 11, 12, 13, 14};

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

        try {
            Class<?> sdlHints = Class.forName("org.lwjgl.sdl.SDLHints");
            Method mSetHint = sdlHints.getMethod("SDL_SetHint", CharSequence.class, CharSequence.class);
            mSetHint.invoke(null, "SDL_JOYSTICK_ALLOW_BACKGROUND_EVENTS", "1");
        } catch (Throwable t) {
            HakuLib.LOGGER.debug("SDL_SetHint background events skipped: {}", t.getClass().getSimpleName());
        }

        try {
            Class<?> sdlInit = Class.forName("org.lwjgl.sdl.SDLInit");
            Method mInitSubSystem = sdlInit.getMethod("SDL_InitSubSystem", int.class);
            mInitSubSystem.invoke(null, SDL_INIT_JOYSTICK | SDL_INIT_GAMEPAD);
        } catch (Throwable t) {
            HakuLib.LOGGER.debug("SDL_InitSubSystem skipped: {}", t.getClass().getSimpleName());
        }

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
        }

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
        }

        refreshDevices();

        // Some game builds (Minecraft 26.1 / 26.2 in particular) ship without the LWJGL SDL3
        // bindings, so SDL finds nothing at all. GLFW is always there - use it as a second backend
        // so controllers keep working on every supported version.
        if (connectedGamepads.isEmpty() && initGlfw()) {
            usingGlfw = true;
            refreshGlfwDevices();
        }

        HakuLib.LOGGER.info(
                "HakuLib controller backend={} (sdlGamepad={}, sdlJoystick={}, glfw={}, detected={}).",
                usingGlfw ? "GLFW" : "SDL3",
                sdlGamepadAvailable,
                sdlJoystickAvailable,
                glfwAvailable,
                connectedGamepads.size()
        );
    }

    public void refreshDevices() {
        connectedGamepads.clear();
        if (usingGlfw) {
            refreshGlfwDevices();
            return;
        }
        Set<Integer> seenInstanceIds = new HashSet<>();
        int slot = 0;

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
                HakuLib.LOGGER.debug("SDLGamepad enumeration error: {}", t.getMessage());
            }
        }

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
                HakuLib.LOGGER.debug("SDLJoystick enumeration error: {}", t.getMessage());
            }
        }
    }

    private boolean initGlfw() {
        try {
            Class<?> glfw = Class.forName("org.lwjgl.glfw.GLFW");
            mGlfwJoystickPresent = glfw.getMethod("glfwJoystickPresent", int.class);
            mGlfwGetJoystickAxes = glfw.getMethod("glfwGetJoystickAxes", int.class);
            mGlfwGetJoystickButtons = glfw.getMethod("glfwGetJoystickButtons", int.class);
            try {
                mGlfwJoystickIsGamepad = glfw.getMethod("glfwJoystickIsGamepad", int.class);
            } catch (Throwable ignored) {
            }
            try {
                mGlfwGetGamepadName = glfw.getMethod("glfwGetGamepadName", int.class);
            } catch (Throwable ignored) {
            }
            try {
                mGlfwGetJoystickName = glfw.getMethod("glfwGetJoystickName", int.class);
            } catch (Throwable ignored) {
            }
            glfwAvailable = true;
            return true;
        } catch (Throwable t) {
            glfwAvailable = false;
            HakuLib.LOGGER.info("No GLFW joystick backend either: {}", t.getClass().getSimpleName());
            return false;
        }
    }

    private void refreshGlfwDevices() {
        connectedGamepads.clear();
        if (!glfwAvailable) {
            return;
        }
        int slot = 0;
        for (int jid = 0; jid <= 15; jid++) {
            try {
                if (!Boolean.TRUE.equals(mGlfwJoystickPresent.invoke(null, jid))) {
                    continue;
                }
                boolean standard = mGlfwJoystickIsGamepad != null
                        && Boolean.TRUE.equals(mGlfwJoystickIsGamepad.invoke(null, jid));
                String name = readGlfwName(jid, standard);
                connectedGamepads.add(new ConnectedGamepad(slot++, jid, name, standard));
            } catch (Throwable ignored) {
            }
        }
    }

    private String readGlfwName(int jid, boolean standard) {
        try {
            Object name = (standard && mGlfwGetGamepadName != null)
                    ? mGlfwGetGamepadName.invoke(null, jid)
                    : (mGlfwGetJoystickName != null ? mGlfwGetJoystickName.invoke(null, jid) : null);
            if (name instanceof String s && !s.isBlank()) {
                return s;
            }
        } catch (Throwable ignored) {
        }
        return "Controller #" + (jid + 1);
    }

    private void pollGlfwDevice(ConnectedGamepad pad, float dz, float sens, boolean invertY, InputState targetState) {
        try {
            FloatBuffer axes = (FloatBuffer) mGlfwGetJoystickAxes.invoke(null, pad.instanceId());
            ByteBuffer buttons = (ByteBuffer) mGlfwGetJoystickButtons.invoke(null, pad.instanceId());

            float lx = axis(axes, 0);
            float ly = axis(axes, 1);
            float rx = axis(axes, 2);
            float ry = axis(axes, 3);
            float lt = axis(axes, 4);
            float rt = axis(axes, 5);

            targetState.moveStrafe = -applyDeadzone(lx, dz);
            targetState.moveForward = -applyDeadzone(ly, dz);
            targetState.lookDeltaX = applySmoothLookCurve(applyDeadzone(rx, dz)) * sens * 6.0f;
            targetState.lookDeltaY = (invertY ? -1.0f : 1.0f)
                    * applySmoothLookCurve(applyDeadzone(ry, dz)) * sens * 6.0f;

            targetState.jump = glfwButton(buttons, 0);
            targetState.sneak = glfwButton(buttons, 1);
            targetState.swapOffhand = glfwButton(buttons, 2);
            targetState.openInventory = glfwButton(buttons, 3);
            targetState.pauseMenu = glfwButton(buttons, 7);
            targetState.sprint = glfwButton(buttons, 9);
            targetState.togglePerspective = glfwButton(buttons, 11);
            targetState.dropItem = glfwButton(buttons, 13);
            targetState.attack = rt > 0.35f;
            targetState.useItem = lt > 0.35f;

            int hotbar = 0;
            if (glfwButton(buttons, 5)) {
                hotbar += 1;
            }
            if (glfwButton(buttons, 4)) {
                hotbar -= 1;
            }
            targetState.hotbarDelta = hotbar;
        } catch (Throwable t) {
            targetState.clearAll();
        }
    }

    private static float axis(FloatBuffer axes, int index) {
        if (axes == null || index >= axes.capacity()) {
            return 0.0f;
        }
        return Math.max(-1.0f, Math.min(1.0f, axes.get(index)));
    }

    private static boolean glfwButton(ByteBuffer buttons, int index) {
        if (buttons == null || index >= buttons.capacity()) {
            return false;
        }
        return buttons.get(index) != 0;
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
     * Smooth quadratic response curve for Right Stick camera aiming (precise small movements, fast turns).
     */
    public static float applySmoothLookCurve(float value) {
        return value * Math.abs(value);
    }

    public boolean isSouthPressed(int deviceIndex) {
        return isStandardOrGenericButtonPressed(deviceIndex, SDL_GAMEPAD_BUTTON_SOUTH, 0);
    }

    public boolean isEastPressed(int deviceIndex) {
        return isStandardOrGenericButtonPressed(deviceIndex, SDL_GAMEPAD_BUTTON_EAST, 1);
    }

    public int getFirstPressedButtonIndex(int deviceIndex) {
        if (!initialized) {
            initialize();
        }
        if (deviceIndex < 0 || deviceIndex >= connectedGamepads.size()) {
            return -1;
        }
        ConnectedGamepad pad = connectedGamepads.get(deviceIndex);
        if (usingGlfw) {
            try {
                ByteBuffer buttons = (ByteBuffer) mGlfwGetJoystickButtons.invoke(null, pad.instanceId());
                if (buttons == null) {
                    return -1;
                }
                for (int b = 0; b < buttons.capacity() && b < GLFW_TO_SDL.length; b++) {
                    if (buttons.get(b) != 0) {
                        return GLFW_TO_SDL[b];
                    }
                }
            } catch (Throwable ignored) {
            }
            return -1;
        }
        if (pad.isStandardGamepad()) {
            long handle = openGamepadHandles.getOrDefault(pad.instanceId(), 0L);
            if (handle == 0L) {
                return -1;
            }
            for (int b = 0; b <= 15; b++) {
                if (readGamepadButton(handle, b)) {
                    return b;
                }
            }
            return -1;
        } else {
            long handle = openJoystickHandles.getOrDefault(pad.instanceId(), 0L);
            if (handle == 0L) {
                return -1;
            }
            for (int b = 0; b < 16; b++) {
                if (readJoystickButton(handle, b)) {
                    return b;
                }
            }
            return -1;
        }
    }

    public boolean isAnyButtonPressed(int deviceIndex) {
        if (!initialized) {
            initialize();
        }
        if (deviceIndex < 0 || deviceIndex >= connectedGamepads.size()) {
            return false;
        }
        ConnectedGamepad pad = connectedGamepads.get(deviceIndex);
        if (usingGlfw) {
            try {
                ByteBuffer buttons = (ByteBuffer) mGlfwGetJoystickButtons.invoke(null, pad.instanceId());
                if (buttons == null) {
                    return false;
                }
                for (int b = 0; b < buttons.capacity(); b++) {
                    if (buttons.get(b) != 0) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {
            }
            return false;
        }
        if (pad.isStandardGamepad()) {
            long handle = openGamepadHandles.getOrDefault(pad.instanceId(), 0L);
            if (handle == 0L) {
                return false;
            }
            for (int b = 0; b <= 10; b++) {
                if (readGamepadButton(handle, b)) {
                    return true;
                }
            }
            return false;
        } else {
            long handle = openJoystickHandles.getOrDefault(pad.instanceId(), 0L);
            if (handle == 0L) {
                return false;
            }
            for (int b = 0; b <= 11; b++) {
                if (readJoystickButton(handle, b)) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Reads one raw SDL button index for the given device (standard gamepad mapping or generic joystick),
     * so per-player remapped bindings (see PlayerInputProfile#getBinding) can be honoured directly.
     * Returns false for out-of-range devices/buttons instead of throwing, so GUI code stays safe.
     */
    public boolean isButtonPressed(int deviceIndex, int button) {
        if (!initialized) {
            initialize();
        }
        if (deviceIndex < 0 || deviceIndex >= connectedGamepads.size() || button < 0) {
            return false;
        }
        ConnectedGamepad pad = connectedGamepads.get(deviceIndex);
        if (usingGlfw) {
            int mapped = (button >= 0 && button < SDL_TO_GLFW.length) ? SDL_TO_GLFW[button] : button;
            try {
                ByteBuffer buttons = (ByteBuffer) mGlfwGetJoystickButtons.invoke(null, pad.instanceId());
                return glfwButton(buttons, mapped);
            } catch (Throwable t) {
                return false;
            }
        }
        if (pad.isStandardGamepad()) {
            long handle = openGamepadHandles.getOrDefault(pad.instanceId(), 0L);
            return handle != 0L && readGamepadButton(handle, button);
        }
        long handle = openJoystickHandles.getOrDefault(pad.instanceId(), 0L);
        return handle != 0L && readJoystickButton(handle, button);
    }

    private boolean isStandardOrGenericButtonPressed(int deviceIndex, int standardBtn, int genericBtn) {
        if (!initialized) {
            initialize();
        }
        if (deviceIndex < 0 || deviceIndex >= connectedGamepads.size()) {
            return false;
        }
        ConnectedGamepad pad = connectedGamepads.get(deviceIndex);
        if (pad.isStandardGamepad()) {
            long handle = openGamepadHandles.getOrDefault(pad.instanceId(), 0L);
            return handle != 0L && readGamepadButton(handle, standardBtn);
        } else {
            long handle = openJoystickHandles.getOrDefault(pad.instanceId(), 0L);
            return handle != 0L && readJoystickButton(handle, genericBtn);
        }
    }

    public void pollDevice(int deviceIndex, float deadzone, float sensitivity, boolean invertY, InputState targetState) {
        if (!initialized) {
            initialize();
        }
        if (deviceIndex < 0 || deviceIndex >= connectedGamepads.size()) {
            targetState.clearAll();
            return;
        }

        ConnectedGamepad pad = connectedGamepads.get(deviceIndex);
        if (usingGlfw) {
            pollGlfwDevice(pad, deadzone, sensitivity, invertY, targetState);
        } else if (pad.isStandardGamepad()) {
            pollStandardGamepad(pad, deadzone, sensitivity, invertY, targetState);
        } else {
            pollGenericJoystick(pad, deadzone, sensitivity, invertY, targetState);
        }
    }

    private void pollStandardGamepad(ConnectedGamepad pad, float dz, float sens, boolean invertY, InputState targetState) {
        long handle = openGamepadHandles.getOrDefault(pad.instanceId(), 0L);
        if (handle == 0L) {
            targetState.clearAll();
            return;
        }

        float lx = applyDeadzone(readGamepadAxis(handle, SDL_GAMEPAD_AXIS_LEFTX), dz);
        float ly = applyDeadzone(readGamepadAxis(handle, SDL_GAMEPAD_AXIS_LEFTY), dz);
        float rx = applySmoothLookCurve(applyDeadzone(readGamepadAxis(handle, SDL_GAMEPAD_AXIS_RIGHTX), dz));
        float ry = applySmoothLookCurve(applyDeadzone(readGamepadAxis(handle, SDL_GAMEPAD_AXIS_RIGHTY), dz));

        targetState.moveStrafe = -lx;
        targetState.moveForward = -ly;
        targetState.lookDeltaX = rx * sens * 6.0f;
        targetState.lookDeltaY = (invertY ? -ry : ry) * sens * 6.0f;

        targetState.jump = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_SOUTH);
        targetState.sneak = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_EAST);
        targetState.sprint = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_LEFT_STICK);
        targetState.openInventory = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_NORTH);
        targetState.swapOffhand = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_WEST)
                || readGamepadButton(handle, SDL_GAMEPAD_BUTTON_DPAD_LEFT);
        targetState.dropItem = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_DPAD_DOWN);
        targetState.togglePerspective = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_DPAD_UP);
        targetState.pauseMenu = readGamepadButton(handle, SDL_GAMEPAD_BUTTON_START);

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

    private void pollGenericJoystick(ConnectedGamepad pad, float dz, float sens, boolean invertY, InputState targetState) {
        long handle = openJoystickHandles.getOrDefault(pad.instanceId(), 0L);
        if (handle == 0L) {
            targetState.clearAll();
            return;
        }

        float lx = applyDeadzone(readJoystickAxis(handle, 0), dz);
        float ly = applyDeadzone(readJoystickAxis(handle, 1), dz);
        float rx = applySmoothLookCurve(applyDeadzone(readJoystickAxis(handle, 2), dz));
        float ry = applySmoothLookCurve(applyDeadzone(readJoystickAxis(handle, 3), dz));

        targetState.moveStrafe = -lx;
        targetState.moveForward = -ly;
        targetState.lookDeltaX = rx * sens * 6.0f;
        targetState.lookDeltaY = (invertY ? -ry : ry) * sens * 6.0f;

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
