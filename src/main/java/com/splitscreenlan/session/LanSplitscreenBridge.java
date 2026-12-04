package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.GameType;

/**
 * Manages the local LAN endpoint for single-window split-screen sessions.
 * Automatically detects or publishes the integrated server on localhost when split-screen is active,
 * allowing Player 2..4 slots to connect over loopback LAN without external server setup.
 */
public final class LanSplitscreenBridge {
    private String lanHost = "127.0.0.1";
    private int lanPort = -1;
    private boolean autoPublished = false;

    public void tick(Minecraft client) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (!config.isSplitscreenEnabled() || client.level == null) {
            return;
        }

        IntegratedServer server = client.getSingleplayerServer();
        if (server != null) {
            if (server.isPublished()) {
                this.lanHost = "127.0.0.1";
                this.lanPort = server.getPort();
            } else if (!autoPublished) {
                GameType gameType = server.getDefaultGameType();
                int port = 25565;
                if (server.publishServer(gameType, false, port)) {
                    this.lanHost = "127.0.0.1";
                    this.lanPort = port;
                    this.autoPublished = true;
                    SplitscreenLanClient.LOGGER.info(
                            "Auto-published integrated server to LAN on 127.0.0.1:{} for Splitscreen.",
                            port
                    );
                }
            }
        }
    }

    public void reset() {
        this.lanPort = -1;
        this.autoPublished = false;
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
