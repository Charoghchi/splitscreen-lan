package com.splitscreenlan.compat;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Version-safe bridge that feeds artificial mouse events into any vanilla/modded {@link Screen}.
 *
 * <p>Everything is resolved reflectively against the running game classes, exactly like
 * {@link ClientGui} does for screens, so this class compiles against every supported Minecraft
 * version and simply degrades to "no virtual cursor" instead of crashing when a signature differs.</p>
 */
public final class ScreenMouseBridge {
    private static final String CONTAINER_SCREEN = "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen";
    private static final String SLOT_CLASS = "net.minecraft.world.inventory.Slot";
    private static final String CLICK_TYPE_CLASS = "net.minecraft.world.inventory.ClickType";

    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();
    private static boolean resolved = false;
    private static boolean usable = false;

    private static Method mMouseMoved;
    private static Method mMouseClicked;
    private static Method mMouseReleased;
    private static Method mMouseDragged;
    private static Method mMouseScrolled;
    private static Field fWidth;
    private static Field fHeight;

    private static Method mSlotUnderMouse;
    private static Method mSlotClicked;
    private static Class<?> cSlot;
    private static Field fSlotIndex;
    private static Object quickMoveType;

    private ScreenMouseBridge() {
    }

    private static synchronized void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;

        mMouseMoved = findMethod(Screen.class, "mouseMoved", double.class, double.class);
        mMouseClicked = findMethod(Screen.class, "mouseClicked", double.class, double.class, int.class);
        mMouseReleased = findMethod(Screen.class, "mouseReleased", double.class, double.class, int.class);
        mMouseDragged = findMethod(Screen.class, "mouseDragged", double.class, double.class, int.class, double.class, double.class);
        mMouseScrolled = findMethod(Screen.class, "mouseScrolled", double.class, double.class, double.class, double.class);
        if (mMouseScrolled == null) {
            // Older signature: mouseScrolled(double, double, double)
            mMouseScrolled = findMethod(Screen.class, "mouseScrolled", double.class, double.class, double.class);
        }

        fWidth = findField(Screen.class, "width");
        fHeight = findField(Screen.class, "height");

        try {
            Class<?> container = Class.forName(CONTAINER_SCREEN);
            mSlotUnderMouse = findMethod(container, "getSlotUnderMouse");
            cSlot = Class.forName(SLOT_CLASS);
            fSlotIndex = findField(cSlot, "index");
            Class<?> clickType = Class.forName(CLICK_TYPE_CLASS);
            for (Object constant : clickType.getEnumConstants()) {
                if (constant instanceof Enum<?> e && "QUICK_MOVE".equals(e.name())) {
                    quickMoveType = constant;
                }
            }
            if (cSlot != null && quickMoveType != null) {
                mSlotClicked = findMethod(container, "slotClicked", cSlot, int.class, int.class, clickType);
            }
        } catch (Throwable t) {
            mSlotClicked = null;
        }

        usable = mMouseMoved != null || mMouseClicked != null || mMouseScrolled != null;
        SplitscreenLanClient.LOGGER.info(
                "Virtual cursor bridge: move={}, click={}, release={}, drag={}, scroll={}, quickMove={}, size={}",
                mMouseMoved != null,
                mMouseClicked != null,
                mMouseReleased != null,
                mMouseDragged != null,
                mMouseScrolled != null,
                mSlotClicked != null,
                fWidth != null && fHeight != null
        );
    }

    public static boolean isUsable() {
        resolve();
        return usable;
    }

    public static int width(Screen screen) {
        resolve();
        try {
            if (fWidth != null) {
                return Math.max(1, fWidth.getInt(screen));
            }
        } catch (Throwable ignored) {
        }
        return 640;
    }

    public static int height(Screen screen) {
        resolve();
        try {
            if (fHeight != null) {
                return Math.max(1, fHeight.getInt(screen));
            }
        } catch (Throwable ignored) {
        }
        return 360;
    }

    public static void move(Screen screen, double x, double y) {
        resolve();
        invoke(mMouseMoved, "mouseMoved", screen, x, y);
    }

    public static void click(Screen screen, double x, double y, int button) {
        resolve();
        invoke(mMouseClicked, "mouseClicked", screen, x, y, button);
    }

    public static void release(Screen screen, double x, double y, int button) {
        resolve();
        invoke(mMouseReleased, "mouseReleased", screen, x, y, button);
    }

    public static void drag(Screen screen, double x, double y, int button, double dragX, double dragY) {
        resolve();
        invoke(mMouseDragged, "mouseDragged", screen, x, y, button, dragX, dragY);
    }

    /**
     * Mouse wheel input. {@code amount} is one notch: +1 scrolls down, -1 scrolls up (vanilla convention).
     */
    public static void scroll(Screen screen, double x, double y, double amount) {
        resolve();
        if (mMouseScrolled == null) {
            return;
        }
        if (mMouseScrolled.getParameterCount() == 4) {
            invoke(mMouseScrolled, "mouseScrolled", screen, x, y, 0.0D, amount);
        } else {
            invoke(mMouseScrolled, "mouseScrolled", screen, x, y, amount);
        }
    }

    /**
     * Console "quick move": shifts the stack under the virtual cursor, exactly like shift+left click.
     */
    public static boolean quickMove(Screen screen) {
        resolve();
        if (mSlotClicked == null || mSlotUnderMouse == null || fSlotIndex == null || quickMoveType == null) {
            return false;
        }
        try {
            Object slot = mSlotUnderMouse.invoke(screen);
            if (slot == null) {
                return false;
            }
            int index = fSlotIndex.getInt(slot);
            mSlotClicked.invoke(screen, slot, index, 0, quickMoveType);
            return true;
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.debug("Quick move failed: {}", t.getClass().getSimpleName());
            return false;
        }
    }

    private static void invoke(Method method, String label, Object target, Object... args) {
        if (method == null || target == null) {
            if (LOGGED.add("missing:" + label)) {
                SplitscreenLanClient.LOGGER.warn("Virtual cursor cannot inject {} on this Minecraft version", label);
            }
            return;
        }
        try {
            method.invoke(target, args);
            if (LOGGED.add("ok:" + label)) {
                SplitscreenLanClient.LOGGER.info("Virtual cursor: {} injection works ({})", label, method.getName());
            }
        } catch (Throwable t) {
            // A screen that rejects injected input must never break rendering.
            if (LOGGED.add("fail:" + label)) {
                SplitscreenLanClient.LOGGER.warn("Virtual cursor {} injection failed: {}", label, t.toString());
            }
        }
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... params) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            Method m = declared(c, name, params);
            if (m != null) {
                return m;
            }
        }
        // Some handlers (mouseMoved) are only declared on the GuiEventListener interface
        return findInterfaceMethod(type, name, params);
    }

    private static Method findInterfaceMethod(Class<?> type, String name, Class<?>... params) {
        try {
            for (Class<?> iface : type.getInterfaces()) {
                Method m = declared(iface, name, params);
                if (m != null) {
                    return m;
                }
                Method nested = findInterfaceMethod(iface, name, params);
                if (nested != null) {
                    return nested;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Method declared(Class<?> type, String name, Class<?>... params) {
        try {
            Method m = type.getDeclaredMethod(name, params);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException ignored) {
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field findField(Class<?> type, String name) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // keep walking up
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }
}
