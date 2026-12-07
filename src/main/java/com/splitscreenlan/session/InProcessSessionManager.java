package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages 1 to 4 in-process split-screen players inside a SINGLE Minecraft client & window.
 * Connects extra players directly to the integrated server via in-memory local channel (zero extra JVM/RAM).
 */
public final class InProcessSessionManager {
    private final List<InProcessPlayerSession> sessions = new ArrayList<>();

    public InProcessSessionManager() {
    }

    public InProcessPlayerSession addPlayer(Minecraft client, int slotIndex, String username, PlayerInputProfile profile) {
        removePlayer(slotIndex);
        Connection conn = InProcessServerConnector.connectToIntegratedServer(client, username);
        InProcessPlayerSession session = new InProcessPlayerSession(slotIndex, username, profile, conn);
        sessions.add(session);
        SplitscreenLanClient.LOGGER.info(
                "Added in-process split-screen player '{}' at slot P{} (single-window mode).",
                username,
                slotIndex + 1
        );
        return session;
    }

    public void removePlayer(int slotIndex) {
        sessions.removeIf(s -> {
            if (s.getSlotIndex() == slotIndex) {
                InProcessServerConnector.disconnect(s.getLocalConnection(), "Splitscreen player left");
                return true;
            }
            return false;
        });
    }

    public void clearExtraPlayers() {
        sessions.removeIf(s -> {
            if (s.getSlotIndex() > 0) {
                InProcessServerConnector.disconnect(s.getLocalConnection(), "Splitscreen closed");
                return true;
            }
            return false;
        });
    }

    public List<InProcessPlayerSession> getActiveSessions() {
        return Collections.unmodifiableList(sessions);
    }

    public int getActivePlayerCount() {
        return Math.max(1, Math.min(SplitscreenConfig.MAX_PLAYERS, sessions.size() + 1));
    }

    public void tickAll() {
        for (InProcessPlayerSession session : sessions) {
            Connection conn = session.getLocalConnection();
            if (conn != null && conn.isConnected()) {
                conn.tick();
            }
        }
    }
}
