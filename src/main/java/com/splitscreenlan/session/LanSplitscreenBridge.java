package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.level.GameType;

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
                GameType gameType = server.getDefaultGameType();
                server.publishServer(gameType, false, port);
                SplitscreenLanClient.LOGGER.info("[splitscreen-lan] world published to LAN on {}:{}", this.lanHost, port);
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
