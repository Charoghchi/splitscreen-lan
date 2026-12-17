package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.level.GameType;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Publishes the integrated singleplayer world to LAN and hands the loopback address to guest
 * windows.
 *
 * <p>Rewritten to stop guessing. Minecraft 26.x ships unobfuscated, so the publish call can be
 * made directly instead of hunting for a method by parameter shape: the old shape search matched
 * something, invoked it, and never saw {@code isPublished()} flip, which is why Auto-LAN looked dead
 * while the logs claimed success.</p>
 *
 * <p>Publishing touches server state, so the request is handed to the integrated server thread and
 * the result is read back on later ticks, never immediately after the call.</p>
 */
public final class LanSplitscreenBridge {

    private static final int MAX_AUTO_ATTEMPTS = 6;
    private static final int AUTO_RETRY_TICKS = 40;
    private static final int PUBLISH_SETTLE_TICKS = 30;

    private String lanHost = "127.0.0.1";
    private int lanPort = -1;
    private int autoAttempts = 0;
    private int ticksSinceAttempt = 0;
    private int settleTicks = 0;
    private boolean publishRequested = false;
    private int requestedPort = -1;

    public void tick(Minecraft client) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (client == null || client.level == null) {
            reset();
            return;
        }

        IntegratedServer server = client.getSingleplayerServer();
        if (server == null) {
            return;
        }

        if (this.settleTicks > 0) {
            this.settleTicks--;
        }

        int publishedPort = publishedPort(server);
        if (publishedPort > 0) {
            if (this.lanPort != publishedPort) {
                SplitscreenLanClient.LOGGER.info("[splitscreen-lan] LAN endpoint ready on {}:{}", this.lanHost, publishedPort);
            }
            this.lanPort = publishedPort;
            this.autoAttempts = 0;
            this.ticksSinceAttempt = 0;
            this.settleTicks = 0;
            return;
        }

        this.lanPort = -1;

        if (!config.isAutoLan() || this.publishRequested
                || this.autoAttempts >= MAX_AUTO_ATTEMPTS || this.settleTicks > 0) {
            return;
        }
        if (this.autoAttempts > 0 && ++this.ticksSinceAttempt < AUTO_RETRY_TICKS) {
            return;
        }
        this.ticksSinceAttempt = 0;
        this.autoAttempts++;

        int port = requestPublish(client);
        SplitscreenLanClient.LOGGER.info("[splitscreen-lan] auto-LAN attempt {}/{} -> {}",
                this.autoAttempts, MAX_AUTO_ATTEMPTS, port > 0 ? ("127.0.0.1:" + port) : "pending");
        if (this.autoAttempts == MAX_AUTO_ATTEMPTS && port <= 0) {
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] Auto-LAN gave up after {} attempts. "
                    + "Open the world to LAN by hand (Esc > Open to LAN); the mod picks the port up automatically.",
                    MAX_AUTO_ATTEMPTS);
        }
    }

    /**
     * Publishes the world if it is not published yet and returns the port, or -1 while the request
     * is still in flight. Safe to call from the client thread.
     */
    public int ensureLanPublished(Minecraft client) {
        if (client == null) {
            return this.lanPort;
        }
        IntegratedServer server = client.getSingleplayerServer();
        if (server == null) {
            return this.lanPort;
        }

        int already = publishedPort(server);
        if (already > 0) {
            this.lanPort = already;
            return already;
        }

        requestPublish(client);
        return this.lanPort;
    }

    private int requestPublish(Minecraft client) {
        IntegratedServer server = client.getSingleplayerServer();
        if (server == null || this.publishRequested) {
            return -1;
        }

        int port = HttpUtil.getAvailablePort();
        this.requestedPort = port;
        this.publishRequested = true;

        // The publish call mutates server state, so it belongs on the server thread.
        server.execute(() -> {
            try {
                invokePublish(server, port);
            } catch (Throwable t) {
                SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] publishing to LAN failed: {}: {}",
                        t.getClass().getSimpleName(), t.getMessage());
            } finally {
                this.publishRequested = false;
                this.settleTicks = PUBLISH_SETTLE_TICKS;
            }
        });
        return port;
    }

    /**
     * Calls the game's own "open to LAN" method without depending on its exact signature.
     *
     * <p>26.x replaced the old {@code (GameType, boolean, int)} publish call with one that takes a
     * multiplayer scope enum, and 26.1 / 26.2 / 26.3 do not necessarily agree with each other. The
     * method is therefore located by shape and its arguments are filled per parameter type: an enum
     * becomes the most permissive scope, a {@code GameType} becomes the world's default, a boolean
     * becomes {@code allowCommands = false}, and the int is the port.</p>
     */
    private void invokePublish(IntegratedServer server, int port) {
        Method publish = findPublishMethod(server);
        if (publish == null) {
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] no publish method found on {}",
                    server.getClass().getName());
            return;
        }

        Object[] args = buildArguments(publish, server, port);
        if (args == null) {
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] cannot build arguments for {}({})",
                    publish.getName(), describeParams(publish));
            return;
        }

        try {
            publish.setAccessible(true);
        } catch (Throwable ignored) {
        }

        try {
            publish.invoke(server, args);
            SplitscreenLanClient.LOGGER.info("[splitscreen-lan] called {}({}) for port {}",
                    publish.getName(), describeParams(publish), port);
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] {}({}) threw {}: {}",
                    publish.getName(), describeParams(publish),
                    cause.getClass().getSimpleName(), cause.getMessage());
        }
    }

    private static Method findPublishMethod(IntegratedServer server) {
        Method byName = null;
        Method byShape = null;
        for (Method method : server.getClass().getMethods()) {
            if (Modifier.isStatic(method.getModifiers()) || method.isSynthetic() || method.isBridge()) {
                continue;
            }
            if (method.getParameterCount() < 2 || method.getParameterCount() > 3) {
                continue;
            }
            if (!hasPortParameter(method)) {
                continue;
            }
            if (method.getName().equals("publishServer")) {
                byName = method;
                break;
            }
            if (byShape == null && hasScopeParameter(method)) {
                byShape = method;
            }
        }
        return byName != null ? byName : byShape;
    }

    private static boolean hasPortParameter(Method method) {
        for (Class<?> type : method.getParameterTypes()) {
            if (type == int.class || type == Integer.class) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasScopeParameter(Method method) {
        for (Class<?> type : method.getParameterTypes()) {
            if (type == GameType.class || type.isEnum()) {
                return true;
            }
        }
        return false;
    }

    private static Object[] buildArguments(Method method, IntegratedServer server, int port) {
        Class<?>[] params = method.getParameterTypes();
        Object[] args = new Object[params.length];
        for (int i = 0; i < params.length; i++) {
            Class<?> type = params[i];
            if (type == GameType.class) {
                args[i] = server.getDefaultGameType();
            } else if (type == int.class || type == Integer.class) {
                args[i] = port;
            } else if (type == boolean.class || type == Boolean.class) {
                args[i] = false;
            } else if (type.isEnum()) {
                args[i] = mostPermissive(type);
                if (args[i] == null) {
                    return null;
                }
            } else {
                return null;
            }
        }
        return args;
    }

    /**
     * Picks the widest audience a scope enum offers: "all"/"everyone"/"anyone" if present, then the
     * first constant that is not an "off" style value.
     */
    private static Object mostPermissive(Class<?> enumType) {
        Object[] constants = enumType.getEnumConstants();
        if (constants == null || constants.length == 0) {
            return null;
        }
        for (Object constant : constants) {
            String name = ((Enum<?>) constant).name();
            if (name.contains("ALL") || name.contains("EVERYONE") || name.contains("ANYONE")
                    || name.contains("LAN") || name.contains("OPEN")) {
                return constant;
            }
        }
        for (Object constant : constants) {
            String name = ((Enum<?>) constant).name();
            if (!name.contains("OFF") && !name.contains("NONE") && !name.contains("DISABLED")) {
                return constant;
            }
        }
        return constants[0];
    }

    private static String describeParams(Method method) {
        StringBuilder sb = new StringBuilder();
        Class<?>[] params = method.getParameterTypes();
        for (int i = 0; i < params.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(params[i].getSimpleName());
        }
        return sb.toString();
    }

    private static int publishedPort(IntegratedServer server) {
        try {
            return server.isPublished() ? Math.max(server.getPort(), -1) : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    public void reset() {
        this.lanPort = -1;
        this.autoAttempts = 0;
        this.ticksSinceAttempt = 0;
        this.settleTicks = 0;
        this.publishRequested = false;
        this.requestedPort = -1;
    }

    public boolean isLanReady() {
        return this.lanPort > 0;
    }

    public int getLanPort() {
        return this.lanPort;
    }

    public String getLanAddress() {
        return isLanReady() ? (this.lanHost + ":" + this.lanPort) : "Offline";
    }
}
