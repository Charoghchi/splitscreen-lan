package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.level.GameType;

import java.lang.reflect.Method;

/**
 * Manages the local LAN endpoint for split-screen sessions.
 * Automatically publishes the integrated singleplayer server to LAN when a 2nd player joins.
 */
public final class LanSplitscreenBridge {
    private String lanHost = "127.0.0.1";
    private int lanPort = -1;
    private boolean autoPublishAttempted = false;

    public void tick(Minecraft client) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (client == null || client.level == null) {
            autoPublishAttempted = false;
            return;
        }

        IntegratedServer server = client.getSingleplayerServer();
        if (server == null) {
            return;
        }

        if (config.isAutoLan() && !server.isPublished() && !autoPublishAttempted) {
            autoPublishAttempted = true;
            ensureLanPublished(client);
        }

        if (server.isPublished()) {
            int port = server.getPort();
            if (port > 0 && port != this.lanPort) {
                this.lanHost = "127.0.0.1";
                this.lanPort = port;
            }
        } else {
            this.lanPort = -1;
        }
    }

    /**
     * Ensures the integrated server is published to LAN on a local port and returns that port.
     */
    public int ensureLanPublished(Minecraft client) {
        if (client == null) {
            return -1;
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
        this.lanHost = "127.0.0.1";
        this.lanPort = port;
        server.execute(() -> {
            if (server.isPublished()) {
                this.lanPort = server.getPort();
                return;
            }
            try {
                for (Method m : server.getClass().getMethods()) {
                    if ("publishServer".equals(m.getName())) {
                        Class<?>[] params = m.getParameterTypes();
                        if (params.length == 3) {
                            m.invoke(server, gameType, false, port);
                            break;
                        } else if (params.length == 4) {
                            m.invoke(server, gameType, false, port, false);
                            break;
                        }
                    }
                }
                if (server.isPublished() && server.getPort() > 0) {
                    this.lanPort = server.getPort();
                    SplitscreenLanClient.LOGGER.info("Auto-published world to LAN on 127.0.0.1:{}", this.lanPort);
                }
            } catch (Throwable t) {
                SplitscreenLanClient.LOGGER.warn("Auto-publish LAN failed: {}", t.getMessage());
            }
        });
        return this.lanPort;
    }

    public void reset() {
        this.lanPort = -1;
        this.autoPublishAttempted = false;
    }

    public boolean isLanReady() {
        return lanPort > 0;
    }

    public String getLanAddress() {
        return isLanReady() ? (lanHost + ":" + lanPort) : "Offline";
    }

    public int getLanPort() {
        return lanPort;
    }
}
