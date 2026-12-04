package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;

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

    public InProcessPlayerSession addPlayer(int slotIndex, String username, PlayerInputProfile profile) {
        removePlayer(slotIndex);
        InProcessPlayerSession session = new InProcessPlayerSession(slotIndex, username, profile);
        sessions.add(session);
        SplitscreenLanClient.LOGGER.info(
                "Added in-process split-screen player '{}' at slot P{} (single-window mode).",
                username,
                slotIndex + 1
        );
        return session;
    }

    public void removePlayer(int slotIndex) {
        sessions.removeIf(s -> s.getSlotIndex() == slotIndex);
    }

    public void clearExtraPlayers() {
        sessions.removeIf(s -> s.getSlotIndex() > 0);
    }

    public List<InProcessPlayerSession> getActiveSessions() {
        return Collections.unmodifiableList(sessions);
    }

    public int getActivePlayerCount() {
        return Math.max(1, Math.min(SplitscreenConfig.MAX_PLAYERS, sessions.size() + 1));
    }
}
