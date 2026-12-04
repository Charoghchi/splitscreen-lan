package com.haku.hakulib.window;

import com.haku.hakulib.HakuLib;
import com.haku.hakulib.viewport.ViewportRect;

import java.lang.reflect.Method;

/**
 * Controls SDL3 window borderless mode, position, size, and display bounds for multi-instance split-screen.
 * Uses safe reflection against LWJGL SDL3 (org.lwjgl.sdl.SDLVideo / SDL_Rect) for Minecraft 26.3+.
 */
public final class SdlWindowLayoutManager {
    public record DisplayBounds(int x, int y, int width, int height) {
    }

    private boolean initialized = false;
    private boolean sdlVideoAvailable = false;

    private Method mSetWindowBordered;
    private Method mSetWindowPosition;
    private Method mSetWindowSize;
    private Method mGetPrimaryDisplay;
    private Method mGetDisplayUsableBounds;
    private Class<?> cSdlRect;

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

            try {
                cSdlRect = Class.forName("org.lwjgl.sdl.SDL_Rect");
                mGetPrimaryDisplay = sdlVideo.getMethod("SDL_GetPrimaryDisplay");
                mGetDisplayUsableBounds = sdlVideo.getMethod("SDL_GetDisplayUsableBounds", int.class, cSdlRect);
            } catch (Throwable ignored) {
                // Display bounds query is optional; fallback will be used
            }
        } catch (Throwable t) {
            sdlVideoAvailable = false;
            HakuLib.LOGGER.debug("SDLVideo window positioning unavailable: {}", t.getClass().getSimpleName());
        }
    }

    /**
     * Queries the primary monitor's usable desktop bounds (excluding taskbar).
     */
    public DisplayBounds getPrimaryDisplayBounds() {
        if (!initialized) {
            initialize();
        }
        if (sdlVideoAvailable && mGetPrimaryDisplay != null && mGetDisplayUsableBounds != null && cSdlRect != null) {
            try {
                int displayId = (Integer) mGetPrimaryDisplay.invoke(null);
                Method mCalloc = cSdlRect.getMethod("calloc");
                Object rect = mCalloc.invoke(null);
                try {
                    Boolean ok = (Boolean) mGetDisplayUsableBounds.invoke(null, displayId, rect);
                    if (Boolean.TRUE.equals(ok)) {
                        int x = (Integer) cSdlRect.getMethod("x").invoke(rect);
                        int y = (Integer) cSdlRect.getMethod("y").invoke(rect);
                        int w = (Integer) cSdlRect.getMethod("w").invoke(rect);
                        int h = (Integer) cSdlRect.getMethod("h").invoke(rect);
                        if (w > 0 && h > 0) {
                            return new DisplayBounds(x, y, w, h);
                        }
                    }
                } finally {
                    cSdlRect.getMethod("free").invoke(rect);
                }
            } catch (Throwable t) {
                HakuLib.LOGGER.debug("SDL display bounds query failed, using fallback: {}", t.getMessage());
            }
        }
        return new DisplayBounds(0, 0, 1920, 1080);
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
