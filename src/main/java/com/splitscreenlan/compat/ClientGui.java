package com.splitscreenlan.compat;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Screen access that works across Minecraft 26.1, 26.2 and 26.3.
 * <p>
 * 26.2 moved {@code setScreen}/{@code screen} from {@link Minecraft} onto {@code Minecraft.gui}.
 * Everything here goes through reflection so a single source tree compiles against every version.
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
    }

    private static Class<?> guiFieldType() {
        return guiField != null ? guiField.getType() : Object.class;
    }

    private static Method method(Class<?> owner, String name, Class<?>... params) throws NoSuchMethodException {
        return owner.getMethod(name, params);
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
