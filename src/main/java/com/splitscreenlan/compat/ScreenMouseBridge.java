package com.splitscreenlan.compat;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/**
 * Sends artificial mouse events to any vanilla/modded {@link Screen}.
 *
 * <p>Everything here is a <b>direct</b> call, not a reflective lookup by name: a running game
 * renames every Minecraft member to intermediary names ({@code method_25402} and friends), so
 * looking methods up by their human-readable name silently finds nothing. Direct calls are remapped
 * to the right names at build time and therefore keep working on every supported version.</p>
 *
 * <p>If a signature ever differs on an older game version the first call throws a
 * {@link LinkageError}; that is caught here once, the bridge switches itself off and the game keeps
 * running (only the virtual cursor is lost).</p>
 *
 * <p>The console "quick move" (shift + click equivalent) still needs reflection, because
 * {@code AbstractContainerScreen#slotClicked} is protected: it is resolved by <b>shape</b>
 * (a method taking {@code Slot, int, int, ClickType}) and never by name.</p>
 */
public final class ScreenMouseBridge {
    private static final String CONTAINER_SCREEN = "net.minecraft.client.gui.screens.inventory.AbstractContainerScreen";
    private static final String SLOT_CLASS = "net.minecraft.world.inventory.Slot";
    private static final String CLICK_TYPE_CLASS = "net.minecraft.world.inventory.ClickType";

    private static boolean directFailed = false;
    private static boolean quickMoveResolved = false;
    private static boolean quickMoveUsable = false;
    private static java.lang.reflect.Method mSlotUnderMouse;
    private static java.lang.reflect.Method mSlotClicked;
    private static java.lang.reflect.Field fSlotIndex;
    private static Object quickMoveType;
    private static boolean loggedFailure = false;

    private ScreenMouseBridge() {
    }

    public static boolean isUsable() {
        return !directFailed;
    }

    public static int width(Screen screen) {
        return Math.max(1, screen.width);
    }

    public static int height(Screen screen) {
        return Math.max(1, screen.height);
    }

    public static void move(Screen screen, double x, double y) {
        if (directFailed) {
            return;
        }
        try {
            screen.mouseMoved(x, y);
        } catch (Throwable t) {
            fail("mouseMoved", t);
        }
    }

    public static void click(Screen screen, double x, double y, int button) {
        if (directFailed) {
            return;
        }
        try {
            screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0)), false);
        } catch (Throwable t) {
            fail("mouseClicked", t);
        }
    }

    public static void release(Screen screen, double x, double y, int button) {
        if (directFailed) {
            return;
        }
        try {
            screen.mouseReleased(new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0)));
        } catch (Throwable t) {
            fail("mouseReleased", t);
        }
    }

    public static void drag(Screen screen, double x, double y, int button, double dragX, double dragY) {
        if (directFailed) {
            return;
        }
        try {
            screen.mouseDragged(new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0)), dragX, dragY);
        } catch (Throwable t) {
            fail("mouseDragged", t);
        }
    }

    /**
     * Mouse wheel input. {@code amount} is one notch: +1 scrolls down, -1 scrolls up (vanilla convention).
     */
    public static void scroll(Screen screen, double x, double y, double amount) {
        if (directFailed) {
            return;
        }
        try {
            screen.mouseScrolled(x, y, 0.0D, amount);
        } catch (Throwable t) {
            fail("mouseScrolled", t);
        }
    }

    /**
     * Console "quick move": shifts the stack under the virtual cursor, exactly like shift + left click.
     */
    public static boolean quickMove(Screen screen) {
        resolveQuickMove();
        if (!quickMoveUsable) {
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
            quickMoveUsable = false;
            SplitscreenLanClient.LOGGER.debug("Quick move disabled: {}", t.getClass().getSimpleName());
            return false;
        }
    }

    private static synchronized void resolveQuickMove() {
        if (quickMoveResolved) {
            return;
        }
        quickMoveResolved = true;
        try {
            Class<?> container = Class.forName(CONTAINER_SCREEN);
            Class<?> slotClass = Class.forName(SLOT_CLASS);
            Class<?> clickType = Class.forName(CLICK_TYPE_CLASS);
            for (Object constant : clickType.getEnumConstants()) {
                if (constant instanceof Enum<?> e && "QUICK_MOVE".equals(e.name())) {
                    quickMoveType = constant;
                }
            }
            // Shape based: one method on a container screen takes (Slot, int, int, ClickType)
            for (java.lang.reflect.Method m : container.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 4 && p[0] == slotClass && p[1] == int.class && p[2] == int.class && p[3] == clickType) {
                    m.setAccessible(true);
                    mSlotClicked = m;
                    break;
                }
            }
            for (java.lang.reflect.Method m : container.getDeclaredMethods()) {
                if (m.getParameterCount() == 0 && m.getReturnType() == slotClass) {
                    m.setAccessible(true);
                    mSlotUnderMouse = m;
                    break;
                }
            }
            for (java.lang.reflect.Field f : slotClass.getDeclaredFields()) {
                if (f.getType() == int.class && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    f.setAccessible(true);
                    fSlotIndex = f;
                    break;
                }
            }
            quickMoveUsable = mSlotClicked != null && mSlotUnderMouse != null && fSlotIndex != null && quickMoveType != null;
        } catch (Throwable t) {
            quickMoveUsable = false;
        }
        SplitscreenLanClient.LOGGER.info("Virtual cursor quick move (shift + click): {}", quickMoveUsable);
    }

    private static void fail(String what, Throwable t) {
        directFailed = true;
        if (!loggedFailure) {
            loggedFailure = true;
            SplitscreenLanClient.LOGGER.warn(
                    "Virtual cursor disabled: {} is not callable on this Minecraft version ({})",
                    what, t.toString());
        }
    }
}
