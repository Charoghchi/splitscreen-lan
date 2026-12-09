package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.level.GameType;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Manages the local LAN endpoint for split-screen sessions: publishes the integrated singleplayer
 * server to LAN and exposes the resulting loopback address to guest windows.
 *
 * <p>The publish call is made reflectively, but <b>never by method name</b>: at runtime the game runs
 * with intermediary mappings, so every Minecraft method is renamed to something like
 * {@code method_24708}. Name based lookups therefore match nothing at all (that is why Auto-LAN used
 * to fail silently). Selection is done by <b>parameter shape</b> instead - a publish method always
 * takes a {@link GameType}, an {@code int} port and optionally a {@code boolean} - which survives
 * mapping changes, obfuscation and renames between 26.1, 26.2 and 26.3.
 *
 * <p>Publishing itself happens on the server thread, so after a successful invocation the bridge waits
 * a few ticks for {@code isPublished()} to flip instead of hammering the server with retries.
 */
public final class LanSplitscreenBridge {
    private static final int MAX_AUTO_ATTEMPTS = 8;
    private static final int AUTO_RETRY_TICKS = 40;
    private static final int PUBLISH_SETTLE_TICKS = 25;

    private String lanHost = "127.0.0.1";
    private int lanPort = -1;
    private int autoAttempts = 0;
    private int ticksSinceAttempt = 0;
    private int settleTicks = 0;
    private boolean dumpedCandidates = false;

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

        // Picked up whether we published the world or the player did it by hand.
        int publishedPort = publishedPort(server);
        if (publishedPort > 0) {
            if (this.lanPort != publishedPort) {
                SplitscreenLanClient.LOGGER.info("[splitscreen-lan] LAN endpoint ready on {}:{}",
                        "127.0.0.1", publishedPort);
            }
            this.lanHost = "127.0.0.1";
            this.lanPort = publishedPort;
            this.autoAttempts = 0;
            this.ticksSinceAttempt = 0;
            this.settleTicks = 0;
            return;
        }

        this.lanPort = -1;

        if (!config.isAutoLan() || this.autoAttempts >= MAX_AUTO_ATTEMPTS || this.settleTicks > 0) {
            return;
        }
        if (this.autoAttempts > 0 && ++this.ticksSinceAttempt < AUTO_RETRY_TICKS) {
            return;
        }
        this.ticksSinceAttempt = 0;
        this.autoAttempts++;

        int port = ensureLanPublished(client);
        SplitscreenLanClient.LOGGER.info("[splitscreen-lan] auto-LAN attempt {}/{} -> {}",
                this.autoAttempts, MAX_AUTO_ATTEMPTS, port > 0 ? ("127.0.0.1:" + port) : "not published");
        if (this.autoAttempts == MAX_AUTO_ATTEMPTS) {
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] giving up on Auto-LAN after {} attempts. "
                    + "Open the world to LAN by hand (Esc > Open to LAN) - the mod picks the port up automatically.",
                    MAX_AUTO_ATTEMPTS);
        }
    }

    /**
     * Publishes the integrated server to LAN on a free loopback port and returns that port, or -1.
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
            this.lanHost = "127.0.0.1";
            this.lanPort = already;
            return already;
        }

        GameType gameType = server.getDefaultGameType();
        int port = HttpUtil.getAvailablePort();
        int published = publish(server, gameType, port);
        if (published > 0) {
            this.lanHost = "127.0.0.1";
            this.lanPort = published;
            SplitscreenLanClient.LOGGER.info("[splitscreen-lan] world published to LAN on 127.0.0.1:{}", published);
            return published;
        }
        return this.lanPort;
    }

    private int publish(IntegratedServer server, GameType gameType, int port) {
        List<Method> candidates = publishCandidates(server);
        if (candidates.isEmpty()) {
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] no publish method found on {}. Dump: {}",
                    server.getClass().getName(), describeMethods(server));
            return -1;
        }

        boolean invoked = false;
        for (Method method : candidates) {
            Object[] args = buildArgs(method, gameType, port);
            if (args == null) {
                continue;
            }
            try {
                method.invoke(server, args);
                invoked = true;
                int now = publishedPort(server);
                SplitscreenLanClient.LOGGER.info("[splitscreen-lan] invoked {}({}) -> published port {}",
                        method.getName(), describeParams(method), now);
                if (now > 0) {
                    return now;
                }
            } catch (Throwable t) {
                Throwable cause = t.getCause() != null ? t.getCause() : t;
                SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] {}({}) threw {}: {}",
                        method.getName(), describeParams(method),
                        cause.getClass().getSimpleName(), cause.getMessage());
            }
        }

        if (invoked) {
            // Vanilla finishes publishing on the server thread; give it a moment before retrying.
            this.settleTicks = PUBLISH_SETTLE_TICKS;
        } else {
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] every publish candidate was rejected. Dump: {}",
                    describeMethods(server));
        }
        return -1;
    }

    /**
     * Finds every method that looks like "publish this world to LAN": it takes a {@link GameType}
     * and an {@code int} port, plus optionally a {@code boolean}. Names are ignored on purpose.
     */
    private static List<Method> publishCandidates(IntegratedServer server) {
        List<Method> candidates = new ArrayList<>();
        // Public methods first, then declared methods up the hierarchy: a version may hide the
        // publish call behind a non-public method or move it into a superclass / interface.
        List<Method> all = new ArrayList<>(List.of(server.getClass().getMethods()));
        for (Class<?> c = server.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Method declared : c.getDeclaredMethods()) {
                if (!all.contains(declared)) {
                    all.add(declared);
                }
            }
        }
        for (Method method : all) {
            if (Modifier.isStatic(method.getModifiers()) || method.isSynthetic() || method.isBridge()) {
                continue;
            }
            Class<?>[] params = method.getParameterTypes();
            if (params.length < 2 || params.length > 4) {
                continue;
            }
            boolean gameType = false;
            boolean port = false;
            boolean onlyKnownTypes = true;
            for (Class<?> type : params) {
                if (type == GameType.class) {
                    gameType = true;
                } else if (type == int.class || type == Integer.class) {
                    port = true;
                } else if (type != boolean.class && type != Boolean.class) {
                    onlyKnownTypes = false;
                }
            }
            if (gameType && port && onlyKnownTypes) {
                try {
                    method.setAccessible(true);
                } catch (Throwable ignored) {
                }
                candidates.add(method);
            }
        }
        // The classic signature (GameType, boolean, int) first, then anything else.
        candidates.sort(Comparator.<Method>comparingInt(LanSplitscreenBridge::rank).thenComparing(Method::getName));
        return candidates;
    }

    private static int rank(Method method) {
        return method.getParameterCount() == 3 ? 0 : 1;
    }

    private static Object[] buildArgs(Method method, GameType gameType, int port) {
        Class<?>[] params = method.getParameterTypes();
        Object[] args = new Object[params.length];
        for (int i = 0; i < params.length; i++) {
            Class<?> type = params[i];
            if (type == GameType.class) {
                args[i] = gameType;
            } else if (type == int.class || type == Integer.class) {
                args[i] = port;
            } else if (type == boolean.class || type == Boolean.class) {
                args[i] = false;
            } else {
                return null;
            }
        }
        return args;
    }

    private static int publishedPort(IntegratedServer server) {
        try {
            return server.isPublished() ? Math.max(server.getPort(), -1) : -1;
        } catch (Throwable t) {
            return -1;
        }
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

    /**
     * Diagnostic dump for bug reports: what the game actually offers on this Minecraft version.
     */
    private String describeMethods(IntegratedServer server) {
        if (this.dumpedCandidates) {
            return "(already logged)";
        }
        this.dumpedCandidates = true;
        StringBuilder sb = new StringBuilder();
        for (Method method : server.getClass().getMethods()) {
            Class<?>[] params = method.getParameterTypes();
            boolean interesting = false;
            for (Class<?> type : params) {
                String name = type.getSimpleName().toLowerCase();
                if (type == GameType.class || name.contains("gamesettings") || name.contains("lan")) {
                    interesting = true;
                    break;
                }
            }
            String methodName = method.getName().toLowerCase();
            if (!interesting && !methodName.contains("port") && !methodName.contains("publish")
                    && !methodName.contains("lan")) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" | ");
            }
            sb.append(method.getName()).append('(').append(describeParams(method)).append(')');
        }
        return sb.length() == 0 ? "none" : sb.toString();
    }

    public void reset() {
        this.lanPort = -1;
        this.autoAttempts = 0;
        this.ticksSinceAttempt = 0;
        this.settleTicks = 0;
        this.dumpedCandidates = false;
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
