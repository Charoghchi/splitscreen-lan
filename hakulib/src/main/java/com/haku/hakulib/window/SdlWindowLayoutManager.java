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
    private Method mSetWindowAlwaysOnTop;
    private Method mSetWindowResizable;
    private Method mSetWindowFullscreen;
    private Method mRestoreWindow;
    private Method mGetWindowPosition;
    private Method mGetWindowSize;
    private Method mGetPrimaryDisplay;
    private Method mGetDisplayUsableBounds;
    private Method mGetDisplayBounds;
    private Method mGetWindowFlags;
    private Method mMinimizeWindow;
    private int minimizedFlag = 0x40;
    private Class<?> cSdlRect;

    private int[] savedBounds = null;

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
            try {
                mSetWindowAlwaysOnTop = sdlVideo.getMethod("SDL_SetWindowAlwaysOnTop", long.class, boolean.class);
                mSetWindowResizable = sdlVideo.getMethod("SDL_SetWindowResizable", long.class, boolean.class);
                mSetWindowFullscreen = sdlVideo.getMethod("SDL_SetWindowFullscreen", long.class, boolean.class);
                mRestoreWindow = sdlVideo.getMethod("SDL_RestoreWindow", long.class);
            } catch (Throwable ignored) {
            }
            try {
                mGetWindowFlags = sdlVideo.getMethod("SDL_GetWindowFlags", long.class);
                mMinimizeWindow = sdlVideo.getMethod("SDL_MinimizeWindow", long.class);
                try {
                    minimizedFlag = (Integer) sdlVideo.getField("SDL_WINDOW_MINIMIZED").get(null);
                } catch (Throwable ignored) {
                    // keep the SDL3 default bit
                }
            } catch (Throwable ignored) {
            }
            try {
                mGetWindowPosition = sdlVideo.getMethod("SDL_GetWindowPosition", long.class, int[].class, int[].class);
                mGetWindowSize = sdlVideo.getMethod("SDL_GetWindowSize", long.class, int[].class, int[].class);
            } catch (Throwable ignored) {
            }
            sdlVideoAvailable = true;

            try {
                cSdlRect = Class.forName("org.lwjgl.sdl.SDL_Rect");
                mGetPrimaryDisplay = sdlVideo.getMethod("SDL_GetPrimaryDisplay");
                try {
                    mGetDisplayUsableBounds = sdlVideo.getMethod("SDL_GetDisplayUsableBounds", int.class, cSdlRect);
                } catch (Throwable ignored) {
                }
                try {
                    mGetDisplayBounds = sdlVideo.getMethod("SDL_GetDisplayBounds", int.class, cSdlRect);
                } catch (Throwable ignored) {
                }
            } catch (Throwable ignored) {
                // Display bounds query is optional; fallback will be used
            }
        } catch (Throwable t) {
            sdlVideoAvailable = false;
            HakuLib.LOGGER.debug("SDLVideo window positioning unavailable: {}", t.getClass().getSimpleName());
        }
    }

    /**
     * Full bounds of the primary monitor, taskbar included.
     *
     * <p>This is what split-screen tiling must use: {@code SDL_GetDisplayUsableBounds} subtracts the
     * operating system's taskbar, which left a bare strip of desktop under tiled windows. The usable
     * bounds are only a fallback for platforms that refuse the plain display query.</p>
     */
    public DisplayBounds getPrimaryDisplayBounds() {
        DisplayBounds full = queryPrimaryDisplayBounds(false);
        if (full != null) {
            return full;
        }
        DisplayBounds usable = queryPrimaryDisplayBounds(true);
        if (usable != null) {
            return usable;
        }
        return new DisplayBounds(0, 0, 1920, 1080);
    }

    /**
     * Primary monitor bounds with the taskbar removed, for callers that explicitly want it.
     */
    public DisplayBounds getPrimaryDisplayUsableBounds() {
        DisplayBounds usable = queryPrimaryDisplayBounds(true);
        return usable != null ? usable : getPrimaryDisplayBounds();
    }

    private DisplayBounds queryPrimaryDisplayBounds(boolean usable) {
        if (!initialized) {
            initialize();
        }
        Method boundsMethod = usable ? mGetDisplayUsableBounds : mGetDisplayBounds;
        if (!sdlVideoAvailable || mGetPrimaryDisplay == null || boundsMethod == null || cSdlRect == null) {
            return null;
        }
        try {
            int displayId = (Integer) mGetPrimaryDisplay.invoke(null);
            Method mCalloc = cSdlRect.getMethod("calloc");
            Object rect = mCalloc.invoke(null);
            try {
                Boolean ok = (Boolean) boundsMethod.invoke(null, displayId, rect);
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
            HakuLib.LOGGER.debug("SDL display bounds query ({}) failed: {}", usable ? "usable" : "full", t.getMessage());
        }
        return null;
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
            if (savedBounds == null && mGetWindowPosition != null && mGetWindowSize != null) {
                int[] px = new int[1];
                int[] py = new int[1];
                int[] pw = new int[1];
                int[] ph = new int[1];
                mGetWindowPosition.invoke(null, sdlWindowHandle, px, py);
                mGetWindowSize.invoke(null, sdlWindowHandle, pw, ph);
                if (pw[0] > 0 && ph[0] > 0) {
                    savedBounds = new int[]{px[0], py[0], pw[0], ph[0]};
                }
            }
            // Ensure window is neither fullscreen nor maximized so SDL_SetWindowPosition/Size always snap cleanly
            if (borderless) {
                if (mSetWindowFullscreen != null) {
                    mSetWindowFullscreen.invoke(null, sdlWindowHandle, false);
                }
                if (mRestoreWindow != null) {
                    mRestoreWindow.invoke(null, sdlWindowHandle);
                }
            }
            mSetWindowBordered.invoke(null, sdlWindowHandle, !borderless);
            // Tiled windows are locked: they cannot be resized away from the layout.
            if (mSetWindowResizable != null) {
                mSetWindowResizable.invoke(null, sdlWindowHandle, !borderless);
            }
            if (mSetWindowAlwaysOnTop != null) {
                mSetWindowAlwaysOnTop.invoke(null, sdlWindowHandle, borderless);
            }
            mSetWindowPosition.invoke(null, sdlWindowHandle, rect.x(), rect.y());
            mSetWindowSize.invoke(null, sdlWindowHandle, rect.width(), rect.height());
            return true;
        } catch (Throwable t) {
            HakuLib.LOGGER.debug("Failed to apply SDL3 window rect {}: {}", rect, t.getMessage());
            return false;
        }
    }

    /**
     * True when the window is minimised. The value of the SDL flag is read from SDL itself, so a
     * different bit layout in a future SDL version does not silently break the check.
     */
    public boolean isMinimised(long sdlWindowHandle) {
        if (!initialized) {
            initialize();
        }
        if (!sdlVideoAvailable || sdlWindowHandle == 0L || mGetWindowFlags == null) {
            return false;
        }
        try {
            Object flags = mGetWindowFlags.invoke(null, sdlWindowHandle);
            long value = ((Number) flags).longValue();
            return (value & minimizedFlag) != 0L;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Minimises the window. Used so one minimised window takes the whole set down with it.
     */
    public void minimizeWindow(long sdlWindowHandle) {
        if (!initialized) {
            initialize();
        }
        if (!sdlVideoAvailable || sdlWindowHandle == 0L || mMinimizeWindow == null) {
            return;
        }
        try {
            mMinimizeWindow.invoke(null, sdlWindowHandle);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Brings a minimised window back.
     */
    public void restoreWindow(long sdlWindowHandle) {
        if (!initialized) {
            initialize();
        }
        if (!sdlVideoAvailable || sdlWindowHandle == 0L || mRestoreWindow == null) {
            return;
        }
        try {
            mRestoreWindow.invoke(null, sdlWindowHandle);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Reads the window's current position and size as {x, y, width, height}, or null when the
     * platform does not expose it. Used to notice that the player moved or resized a tiled window.
     */
    public int[] readWindowBounds(long sdlWindowHandle) {
        if (!initialized) {
            initialize();
        }
        if (!sdlVideoAvailable || sdlWindowHandle == 0L || mGetWindowPosition == null || mGetWindowSize == null) {
            return null;
        }
        try {
            int[] px = new int[1];
            int[] py = new int[1];
            int[] pw = new int[1];
            int[] ph = new int[1];
            mGetWindowPosition.invoke(null, sdlWindowHandle, px, py);
            mGetWindowSize.invoke(null, sdlWindowHandle, pw, ph);
            return new int[]{px[0], py[0], pw[0], ph[0]};
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Restores standard window decorations and original pre-splitscreen bounds when split-screen is disabled.
     */
    public void restoreBorderedWindow(long sdlWindowHandle) {
        if (!initialized) {
            initialize();
        }
        if (!sdlVideoAvailable || sdlWindowHandle == 0L) {
            return;
        }
        try {
            if (mSetWindowAlwaysOnTop != null) {
                mSetWindowAlwaysOnTop.invoke(null, sdlWindowHandle, false);
            }
            if (mSetWindowResizable != null) {
                mSetWindowResizable.invoke(null, sdlWindowHandle, true);
            }
            mSetWindowBordered.invoke(null, sdlWindowHandle, true);
            if (savedBounds != null) {
                mSetWindowPosition.invoke(null, sdlWindowHandle, savedBounds[0], savedBounds[1]);
                mSetWindowSize.invoke(null, sdlWindowHandle, savedBounds[2], savedBounds[3]);
                savedBounds = null;
            }
        } catch (Throwable ignored) {
        }
    }
}
