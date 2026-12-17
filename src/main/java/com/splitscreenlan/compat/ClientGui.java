package com.splitscreenlan.compat;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Screen access that works across Minecraft 26.1, 26.2 and 26.3.
 *
 * <p>26.2 moved {@code setScreen}/{@code screen} from {@link Minecraft} onto {@code Minecraft.gui}.
 * A running game also renames every Minecraft member to intermediary names ({@code field_XXXX},
 * {@code method_XXXX}), so looking these up by their readable name finds nothing in production.
 * The lookup therefore falls back to <b>shape</b>:
 * a non-primitive field on {@code Minecraft} whose type has a {@code (Screen) -> void} setter and a
 * {@code () -> Screen} getter is the GUI holder, and the same shapes are searched directly on
 * {@link Minecraft} for the older layout.</p>
 */
public final class ClientGui {
    private static boolean resolved;
    private static Field guiField;
    private static Method guiSetScreen;
    private static Method guiScreen;
    private static Method clientSetScreen;
    private static Method clientGetScreen;
    private static Field clientScreenField;

    private ClientGui() {
    }

    private static synchronized void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;

        // 1. Readable names first (development runs / launchers that keep named mappings).
        try {
            guiField = Minecraft.class.getField("gui");
        } catch (Throwable ignored) {
        }
        try {
            guiSetScreen = method(guiFieldType(), "setScreen", Screen.class);
            guiScreen = method(guiFieldType(), "screen");
        } catch (Throwable ignored) {
        }
        try {
            clientSetScreen = method(Minecraft.class, "setScreen", Screen.class);
        } catch (Throwable ignored) {
        }
        for (String name : new String[]{"getScreen", "screen"}) {
            try {
                clientGetScreen = method(Minecraft.class, name);
                break;
            } catch (Throwable ignored) {
            }
        }
        try {
            clientScreenField = Minecraft.class.getField("screen");
        } catch (Throwable ignored) {
        }

        // 2. Shape based fallback: works with any mapping, including intermediary names.
        if (guiSetScreen == null || guiScreen == null || guiField == null) {
            for (Field field : Minecraft.class.getDeclaredFields()) {
                Class<?> type = field.getType();
                if (type.isPrimitive() || type == Screen.class || type == Minecraft.class) {
                    continue;
                }
                Method setter = findMethod(type, Screen.class);
                Method getter = findNoArgReturning(type, Screen.class);
                if (setter != null && getter != null) {
                    try {
                        field.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                    guiField = field;
                    guiSetScreen = setter;
                    guiScreen = getter;
                    SplitscreenLanClient.LOGGER.info("Screen access: GUI holder resolved by shape ({})",
                            type.getSimpleName());
                    break;
                }
            }
        }
        if (clientSetScreen == null) {
            clientSetScreen = findMethod(Minecraft.class, Screen.class);
        }
        if (clientGetScreen == null) {
            clientGetScreen = findNoArgReturning(Minecraft.class, Screen.class);
        }
        if (clientScreenField == null) {
            for (Field field : Minecraft.class.getDeclaredFields()) {
                if (field.getType() == Screen.class) {
                    try {
                        field.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                    clientScreenField = field;
                    break;
                }
            }
        }
    }

    /** Human readable summary, logged once so version problems are visible in latest.log. */
    public static String describe() {
        resolve();
        return "guiHolder=" + (guiField != null ? guiField.getType().getSimpleName() : "none")
                + " guiSetScreen=" + (guiSetScreen != null)
                + " guiGetScreen=" + (guiScreen != null)
                + " clientSetScreen=" + (clientSetScreen != null)
                + " clientGetScreen=" + (clientGetScreen != null)
                + " clientScreenField=" + (clientScreenField != null);
    }

    private static Class<?> guiFieldType() {
        return guiField != null ? guiField.getType() : Object.class;
    }

    private static Method method(Class<?> owner, String name, Class<?>... params) throws NoSuchMethodException {
        return owner.getMethod(name, params);
    }

    /** Finds a {@code (Screen) -> void} method on the given type, whatever its name. */
    private static Method findMethod(Class<?> owner, Class<?>... params) {
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() != params.length) {
                    continue;
                }
                Class<?>[] actual = m.getParameterTypes();
                boolean match = true;
                for (int i = 0; i < params.length; i++) {
                    if (actual[i] != params[i]) {
                        match = false;
                        break;
                    }
                }
                if (match && m.getReturnType() == void.class) {
                    try {
                        m.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                    return m;
                }
            }
        }
        return null;
    }

    private static Method findNoArgReturning(Class<?> owner, Class<?> returnType) {
        for (Class<?> c = owner; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getParameterCount() == 0 && m.getReturnType() == returnType) {
                    try {
                        m.setAccessible(true);
                    } catch (Throwable ignored) {
                    }
                    return m;
                }
            }
        }
        return null;
    }

    private static Object gui(Minecraft client) {
        resolve();
        if (guiField == null) {
            return null;
        }
        try {
            return guiField.get(client);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Replaces {@code Minecraft.gui.setScreen(...)} (26.2+) and {@code Minecraft.setScreen(...)} (26.1). */
    public static void setScreen(Minecraft client, Screen screen) {
        if (client == null) {
            return;
        }
        resolve();
        Object gui = gui(client);
        if (gui != null && guiSetScreen != null) {
            try {
                guiSetScreen.invoke(gui, screen);
                return;
            } catch (Throwable ignored) {
            }
        }
        if (clientSetScreen != null) {
            try {
                clientSetScreen.invoke(client, screen);
                return;
            } catch (Throwable ignored) {
            }
        }
        if (clientScreenField != null) {
            try {
                clientScreenField.set(client, screen);
                return;
            } catch (Throwable ignored) {
            }
        }
        SplitscreenLanClient.LOGGER.warn("Could not open screen {} on this Minecraft version", screen);
    }

    /** Returns the currently open screen, or {@code null} when in-game. */
    public static Screen screen(Minecraft client) {
        if (client == null) {
            return null;
        }
        resolve();
        Object gui = gui(client);
        if (gui != null && guiScreen != null) {
            try {
                Object value = guiScreen.invoke(gui);
                if (value instanceof Screen s) {
                    return s;
                }
            } catch (Throwable ignored) {
            }
        }
        if (clientGetScreen != null) {
            try {
                Object value = clientGetScreen.invoke(client);
                if (value instanceof Screen s) {
                    return s;
                }
            } catch (Throwable ignored) {
            }
        }
        if (clientScreenField != null) {
            try {
                Object value = clientScreenField.get(client);
                if (value instanceof Screen s) {
                    return s;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
