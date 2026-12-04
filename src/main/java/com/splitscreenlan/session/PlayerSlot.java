package com.splitscreenlan.session;

import com.splitscreenlan.config.PlayerInputProfile;

/**
 * Represents one local split-screen player slot (0 = primary host, 1..3 = local LAN split-screen players).
 */
public final class PlayerSlot {
    private final int index;
    private boolean connected;

    public PlayerSlot(int index) {
        this.index = index;
        this.connected = (index == 0);
    }

    public int getIndex() {
        return index;
    }

    public boolean isPrimaryHost() {
        return index == 0;
    }

    public boolean isConnected() {
        return connected;
    }

    public void setConnected(boolean connected) {
        this.connected = connected;
    }

    public String getDisplayName(PlayerInputProfile profile) {
        String configured = profile != null ? profile.getPlayerName() : null;
        return (configured != null && !configured.isBlank()) ? configured : "Player" + (index + 1);
    }
}
