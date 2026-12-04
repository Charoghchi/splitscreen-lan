package com.haku.hakulib.window;

import com.haku.hakulib.HakuLib;
import com.haku.hakulib.viewport.ViewportRect;

import java.lang.reflect.Method;

/**
 * Controls SDL3 window borderless mode, position, and size for multi-instance split-screen.
 * Uses safe reflection against LWJGL SDL3 (org.lwjgl.sdl.SDLVideo) for Minecraft 26.3+.
 */
public final class SdlWindowLayoutManager {
    private boolean initialized = false;
    private boolean sdlVideoAvailable = false;

    private Method mSetWindowBordered;
    private Method mSetWindowPosition;
    private Method mSetWindowSize;

    public void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            Class<?> sdlVideo = Class.forName("org.lwjgl.sdl.SDLVideo");
            mSetWindowBordered = sdlVideo.getMethod("SDL_SetWindowBordered", long.class, boolean.class);
            mSetWindowPosition = sdlVideo.getMethod("SDL_SetWindowPosition", long.class, int.class, int.class);
            mSetWindowSize = sdlVideo.getMethod("SDL_SetWindowSize", long.class, int.class, int.class);
            sdlVideoAvailable = true;
        } catch (Throwable t) {
            sdlVideoAvailable = false;
            HakuLib.LOGGER.debug("SDLVideo window positioning unavailable: {}", t.getClass().getSimpleName());
        }
    }

    /**
     * Positions and resizes the given SDL3 window handle to match a split-screen ViewportRect.
     */
    public boolean applyViewportWindow(long sdlWindowHandle, ViewportRect rect, boolean borderless) {
        if (!initialized) {
            initialize();
        }
        if (!sdlVideoAvailable || sdlWindowHandle == 0L || rect == null || !rect.isValid()) {
            return false;
        }
        try {
            mSetWindowBordered.invoke(null, sdlWindowHandle, !borderless);
            mSetWindowPosition.invoke(null, sdlWindowHandle, rect.x(), rect.y());
            mSetWindowSize.invoke(null, sdlWindowHandle, rect.width(), rect.height());
            return true;
        } catch (Throwable t) {
            HakuLib.LOGGER.debug("Failed to apply SDL3 window rect {}: {}", rect, t.getMessage());
            return false;
        }
    }

    /**
     * Restores standard window decorations when split-screen is disabled.
     */
    public void restoreBorderedWindow(long sdlWindowHandle) {
        if (!initialized) {
            initialize();
        }
        if (!sdlVideoAvailable || sdlWindowHandle == 0L) {
            return;
        }
        try {
            mSetWindowBordered.invoke(null, sdlWindowHandle, true);
        } catch (Throwable ignored) {
        }
    }
}
