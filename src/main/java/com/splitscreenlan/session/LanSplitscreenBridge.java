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
 * Manages the local LAN endpoint for split-screen sessions.
 * Automatically publishes the integrated singleplayer server to LAN when split-screen is on.
 * <p>
 * The publish API is invoked reflectively because its signature differs between
 * Minecraft 26.1, 26.2 and 26.3; every candidate overload is tried and logged.
 */
public final class LanSplitscreenBridge {
    private static final int MAX_AUTO_ATTEMPTS = 8;
    private static final int AUTO_RETRY_TICKS = 40;

    private String lanHost = "127.0.0.1";
    private int lanPort = -1;
    private boolean autoPublishAttempted = false;
    private int autoAttempts = 0;
    private int ticksSinceAttempt = 0;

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

        if (server.isPublished()) {
            int port = server.getPort();
            if (port > 0) {
                this.lanHost = "127.0.0.1";
                this.lanPort = port;
            }
            this.autoPublishAttempted = true;
            this.autoAttempts = 0;
            return;
        }

        this.lanPort = -1;

        // Auto-LAN: keep retrying for a while instead of giving up after a single failure.
        if (!config.isAutoLan() || this.autoAttempts >= MAX_AUTO_ATTEMPTS) {
            return;
        }
        if (++this.ticksSinceAttempt < AUTO_RETRY_TICKS && this.autoAttempts > 0) {
            return;
        }
        this.ticksSinceAttempt = 0;
        this.autoPublishAttempted = true;
        this.autoAttempts++;
        SplitscreenLanClient.LOGGER.info("[splitscreen-lan] auto-LAN attempt {} on port {}", this.autoAttempts,
                ensureLanPublished(client));
    }

    /**
     * Ensures the integrated server is published to LAN on a local port and returns that port, or -1.
     */
    public int ensureLanPublished(Minecraft client) {
        if (client == null) {
            return lanPort;
        }
        IntegratedServer server = client.getSingleplayerServer();
        if (server == null) {
            return lanPort;
        }
        if (server.isPublished() && server.getPort() > 0) {
            this.lanPort = server.getPort();
            return this.lanPort;
        }

        int port = HttpUtil.getAvailablePort();
        GameType gameType = server.getDefaultGameType();

        // Call it exactly like the vanilla "Open to LAN" button does: from the calling thread.
        int published = publish(server, gameType, port);
        if (published > 0) {
            this.lanHost = "127.0.0.1";
            this.lanPort = published;
            SplitscreenLanClient.LOGGER.info("[splitscreen-lan] world published to LAN on 127.0.0.1:{}", published);
            return this.lanPort;
        }

        SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] auto-LAN failed on port {}. Candidates: {}",
                port, describePublishMethods(server));
        return lanPort;
    }

    private int publish(IntegratedServer server, GameType gameType, int port) {
        for (Method method : server.getClass().getMethods()) {
            if (!isPublishCandidate(method)) {
                continue;
            }
            Object[] args = buildArgs(method, gameType, port);
            if (args == null) {
                continue;
            }
            try {
                Object result = method.invoke(server, args);
                SplitscreenLanClient.LOGGER.info("[splitscreen-lan] called {} -> {}", signature(method), result);
            } catch (Throwable t) {
                Throwable cause = t.getCause() != null ? t.getCause() : t;
                SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] {} threw {}: {}",
                        signature(method), cause.getClass().getSimpleName(), cause.getMessage());
                continue;
            }
            if (server.isPublished()) {
                return server.getPort() > 0 ? server.getPort() : port;
            }
        }
        return server.isPublished() ? (server.getPort() > 0 ? server.getPort() : port) : -1;
    }

    private static boolean isPublishCandidate(Method method) {
        String name = method.getName().toLowerCase();
        if (!name.contains("publish") && !name.contains("lantolan") && !name.contains("opentolan")) {
            return false;
        }
        if (Modifier.isStatic(method.getModifiers())) {
            return false;
        }
        Class<?>[] params = method.getParameterTypes();
        return params.length >= 2 && params.length <= 5;
    }

    private static Object[] buildArgs(Method method, GameType gameType, int port) {
        Class<?>[] params = method.getParameterTypes();
        Object[] args = new Object[params.length];
        for (int i = 0; i < params.length; i++) {
            Class<?> type = params[i];
            if (type == boolean.class || type == Boolean.class) {
                args[i] = false;
            } else if (type == int.class || type == Integer.class) {
                args[i] = port;
            } else if (type.isAssignableFrom(GameType.class) || type == GameType.class) {
                args[i] = gameType;
            } else {
                return null;
            }
        }
        return args;
    }

    private static String signature(Method method) {
        StringBuilder sb = new StringBuilder(method.getName()).append('(');
        Class<?>[] params = method.getParameterTypes();
        for (int i = 0; i < params.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(params[i].getSimpleName());
        }
        return sb.append(')').toString();
    }

    private static String describePublishMethods(IntegratedServer server) {
        StringBuilder sb = new StringBuilder();
        for (Method method : server.getClass().getMethods()) {
            String name = method.getName().toLowerCase();
            if (name.contains("publish") || name.contains("lan") || name.contains("port")) {
                if (sb.length() > 0) {
                    sb.append(" | ");
                }
                sb.append(signature(method));
            }
        }
        return sb.length() == 0 ? "none" : sb.toString();
    }

    public void reset() {
        this.lanPort = -1;
        this.autoPublishAttempted = false;
        this.autoAttempts = 0;
        this.ticksSinceAttempt = 0;
    }

    public boolean isLanReady() {
        return lanPort > 0;
    }

    public int getLanPort() {
        return lanPort;
    }

    public String getLanAddress() {
        return isLanReady() ? (lanHost + ":" + lanPort) : "Offline";
    }
}
