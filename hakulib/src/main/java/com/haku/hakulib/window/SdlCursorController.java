package com.haku.hakulib.window;

import com.haku.hakulib.HakuLib;

import java.lang.reflect.Method;

/**
 * Hides / restores the operating-system mouse pointer for SDL3 windows.
 *
 * <p>Used by gamepad-only split-screen windows: when a controller player opens a menu the hardware
 * pointer is somewhere else on the desktop (or belongs to another player), so the mod draws its own
 * virtual cursor instead. Everything goes through reflection against LWJGL SDL3/SDL2 so the library
 * keeps working on renderers and Minecraft builds where the SDL bindings differ.</p>
 */
public final class SdlCursorController {
    private Method mHideCursor;
    private Method mShowCursor;
    private Method mShowCursorInt;

    private boolean initialized = false;
    private boolean failureLogged = false;
    private boolean available = false;
    private boolean hidden = false;

    public void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;

        for (String className : new String[]{"org.lwjgl.sdl.SDLMouse", "org.lwjgl.sdl.SDLVideo"}) {
            try {
                Class<?> sdl = Class.forName(className);
                try {
                    mHideCursor = sdl.getMethod("SDL_HideCursor");
                    mShowCursor = sdl.getMethod("SDL_ShowCursor");
                } catch (NoSuchMethodException legacy) {
                    // SDL2 style: SDL_ShowCursor(int toggle)
                    mShowCursorInt = sdl.getMethod("SDL_ShowCursor", int.class);
                }
                available = true;
                HakuLib.LOGGER.info("HakuLib cursor control ready via {}", className);
                return;
            } catch (Throwable ignored) {
                // try the next class
            }
        }

        available = false;
        HakuLib.LOGGER.warn("SDL cursor control unavailable in this game build (system pointer stays visible)");
    }

    /**
     * Shows or hides the hardware pointer. Safe to call every frame: repeats are ignored.
     */
    public void setCursorVisible(boolean visible) {
        if (!initialized) {
            initialize();
        }
        if (!available) {
            return;
        }
        try {
            if (mHideCursor != null && mShowCursor != null) {
                if (visible) {
                    mShowCursor.invoke(null);
                } else {
                    mHideCursor.invoke(null);
                }
                hidden = !visible;
            } else if (mShowCursorInt != null) {
                mShowCursorInt.invoke(null, visible ? 1 : 0);
                hidden = !visible;
            }
        } catch (Throwable t) {
            if (!failureLogged) {
                failureLogged = true;
                HakuLib.LOGGER.warn("SDL cursor toggle failed: {}", t.toString());
            }
        }
    }

    public boolean isCursorHidden() {
        return hidden;
    }

    /** True when SDL reports a usable cursor API in this game build. */
    public boolean isAvailable() {
        if (!initialized) {
            initialize();
        }
        return available;
    }
}
