package com.splitscreenlan.session;

import com.splitscreenlan.config.PlayerInputProfile;
import net.minecraft.network.Connection;

/**
 * Represents one in-process split-screen player (P1..P4) running inside the SINGLE Minecraft JVM & window.
 * No extra client process, no extra window, minimal RAM overhead.
 */
public final class InProcessPlayerSession {
    private final int slotIndex;
    private String username;
    private PlayerInputProfile inputProfile;
    private Connection localConnection;
    private boolean active;

    public InProcessPlayerSession(int slotIndex, String username, PlayerInputProfile inputProfile, Connection localConnection) {
        this.slotIndex = slotIndex;
        this.username = username;
        this.inputProfile = inputProfile;
        this.localConnection = localConnection;
        this.active = true;
    }

    public Connection getLocalConnection() {
        return localConnection;
    }

    public void setLocalConnection(Connection localConnection) {
        this.localConnection = localConnection;
    }

    public int getSlotIndex() {
        return slotIndex;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public PlayerInputProfile getInputProfile() {
        return inputProfile;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
