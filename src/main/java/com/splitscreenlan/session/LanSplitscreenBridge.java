package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;

/**
 * Tracks the active local LAN endpoint for single-window split-screen sessions.
 * Automatically detects when the integrated server is published to LAN so Player 2..4 slots
 * can attach over loopback LAN with zero Mixin conflicts.
 */
public final class LanSplitscreenBridge {
    private String lanHost = "127.0.0.1";
    private int lanPort = -1;

    public void tick(Minecraft client) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (!config.isSplitscreenEnabled() || client.level == null) {
            return;
        }

        IntegratedServer server = client.getSingleplayerServer();
        if (server != null && server.isPublished()) {
            int port = server.getPort();
            if (port > 0 && port != this.lanPort) {
                this.lanHost = "127.0.0.1";
                this.lanPort = port;
                SplitscreenLanClient.LOGGER.info(
                        "Detected published LAN server on {}:{} for Splitscreen.",
                        lanHost,
                        lanPort
                );
            }
        } else if (server != null) {
            this.lanPort = -1;
        }
    }

    public void reset() {
        this.lanPort = -1;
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
