package com.splitscreenlan.config;

/**
 * Per-player input configuration.
 * Every player (1..4) can independently choose Keyboard & Mouse or any SDL Gamepad/Controller.
 */
public final class PlayerInputProfile {
    private int playerIndex;
    private String playerName;
    private InputDeviceType deviceType;
    private int sdlDeviceIndex;
    private String preferredDeviceGuid;
    private float deadzone;
    private float lookSensitivity;
    private boolean invertY;

    public PlayerInputProfile() {
        this(0, "Player1", InputDeviceType.KEYBOARD_MOUSE, -1);
    }

    public PlayerInputProfile(int playerIndex, String playerName, InputDeviceType deviceType, int sdlDeviceIndex) {
        this.playerIndex = playerIndex;
        this.playerName = playerName;
        this.deviceType = deviceType;
        this.sdlDeviceIndex = sdlDeviceIndex;
        this.preferredDeviceGuid = "";
        this.deadzone = 0.15f;
        this.lookSensitivity = 1.0f;
        this.invertY = false;
    }

    public int getPlayerIndex() {
        return playerIndex;
    }

    public void setPlayerIndex(int playerIndex) {
        this.playerIndex = playerIndex;
    }

    public String getPlayerName() {
        return playerName;
    }

    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }

    public InputDeviceType getDeviceType() {
        return deviceType;
    }

    public void setDeviceType(InputDeviceType deviceType) {
        this.deviceType = deviceType;
    }

    public int getSdlDeviceIndex() {
        return sdlDeviceIndex;
    }

    public void setSdlDeviceIndex(int sdlDeviceIndex) {
        this.sdlDeviceIndex = sdlDeviceIndex;
    }

    public String getPreferredDeviceGuid() {
        return preferredDeviceGuid;
    }

    public void setPreferredDeviceGuid(String preferredDeviceGuid) {
        this.preferredDeviceGuid = preferredDeviceGuid;
    }

    public float getDeadzone() {
        return deadzone;
    }

    public void setDeadzone(float deadzone) {
        this.deadzone = Math.max(0.0f, Math.min(0.9f, deadzone));
    }

    public float getLookSensitivity() {
        return lookSensitivity;
    }

    public void setLookSensitivity(float lookSensitivity) {
        this.lookSensitivity = Math.max(0.1f, Math.min(5.0f, lookSensitivity));
    }

    public boolean isInvertY() {
        return invertY;
    }

    public void setInvertY(boolean invertY) {
        this.invertY = invertY;
    }
}
