package com.splitscreenlan.config;

import com.splitscreenlan.viewport.LayoutMode;

import java.util.ArrayList;
import java.util.List;

/**
 * Root configuration model persisted to config/splitscreen-lan.json.
 */
public final class SplitscreenConfig {
    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 4;

    private boolean splitscreenEnabled = true;
    private int playerCount = 2;
    private LayoutMode layoutMode = LayoutMode.HORIZONTAL;
    private boolean aspectRatioCorrection = true;
    private boolean perViewportHud = true;
    private int dividerThicknessPx = 2;
    private int childMaxRamMb = 3072;
    private int windowGapPx = 0;
    private boolean showPlayerLabels = true;
    private boolean autoJoinGuestWindow = true;
    private boolean autoLan = false;
    private List<PlayerInputProfile> playerProfiles = new ArrayList<>();

    public SplitscreenConfig() {
        ensureDefaultProfiles();
    }

    public void ensureDefaultProfiles() {
        if (playerProfiles == null) {
            playerProfiles = new ArrayList<>();
        }
        while (playerProfiles.size() < MAX_PLAYERS) {
            int idx = playerProfiles.size();
            InputDeviceType defaultType = (idx == 0)
                    ? InputDeviceType.KEYBOARD_MOUSE
                    : InputDeviceType.GAMEPAD_SDL;
            int defaultSdlIndex = (idx == 0) ? -1 : (idx - 1);
            playerProfiles.add(new PlayerInputProfile(
                    idx,
                    "Player" + (idx + 1),
                    defaultType,
                    defaultSdlIndex
            ));
        }
    }

    public boolean isSplitscreenEnabled() {
        return splitscreenEnabled;
    }

    public void setSplitscreenEnabled(boolean splitscreenEnabled) {
        this.splitscreenEnabled = splitscreenEnabled;
    }

    public int getPlayerCount() {
        return Math.max(MIN_PLAYERS, Math.min(MAX_PLAYERS, playerCount));
    }

    public void setPlayerCount(int playerCount) {
        this.playerCount = Math.max(MIN_PLAYERS, Math.min(MAX_PLAYERS, playerCount));
    }

    public LayoutMode getLayoutMode() {
        return layoutMode != null ? layoutMode : LayoutMode.HORIZONTAL;
    }

    public void setLayoutMode(LayoutMode layoutMode) {
        this.layoutMode = layoutMode != null ? layoutMode : LayoutMode.HORIZONTAL;
    }

    public boolean isAspectRatioCorrection() {
        return aspectRatioCorrection;
    }

    public void setAspectRatioCorrection(boolean aspectRatioCorrection) {
        this.aspectRatioCorrection = aspectRatioCorrection;
    }

    public boolean isPerViewportHud() {
        return perViewportHud;
    }

    public void setPerViewportHud(boolean perViewportHud) {
        this.perViewportHud = perViewportHud;
    }

    public int getDividerThicknessPx() {
        return Math.max(0, Math.min(16, dividerThicknessPx));
    }

    public void setDividerThicknessPx(int dividerThicknessPx) {
        this.dividerThicknessPx = Math.max(0, Math.min(16, dividerThicknessPx));
    }

    public int getChildMaxRamMb() {
        return Math.max(1024, Math.min(6144, childMaxRamMb));
    }

    public void setChildMaxRamMb(int childMaxRamMb) {
        this.childMaxRamMb = Math.max(1024, Math.min(6144, childMaxRamMb));
    }

    public int getWindowGapPx() {
        return Math.max(0, Math.min(16, windowGapPx));
    }

    public void setWindowGapPx(int windowGapPx) {
        this.windowGapPx = Math.max(0, Math.min(16, windowGapPx));
    }

    public boolean isShowPlayerLabels() {
        return showPlayerLabels;
    }

    public void setShowPlayerLabels(boolean showPlayerLabels) {
        this.showPlayerLabels = showPlayerLabels;
    }

    public boolean isAutoJoinGuestWindow() {
        return autoJoinGuestWindow;
    }

    public void setAutoJoinGuestWindow(boolean autoJoinGuestWindow) {
        this.autoJoinGuestWindow = autoJoinGuestWindow;
    }

    /**
     * Every launch starts clean: split-screen off, two slots, no remembered players.
     *
     * <p>Otherwise the game reopened with a tiled layout saved from last time, opened a single
     * window, and looked broken until the player hunted through the settings.</p>
     */
    public void resetForNewSession() {
        this.splitscreenEnabled = false;
        this.autoLan = false;
        this.playerCount = MIN_PLAYERS;
        ensureDefaultProfiles();
        for (int i = 0; i < playerProfiles.size(); i++) {
            PlayerInputProfile profile = playerProfiles.get(i);
            profile.setPlayerName("Player" + (i + 1));
            profile.setDeviceType(i == 0 ? InputDeviceType.KEYBOARD_MOUSE : InputDeviceType.UNASSIGNED);
            profile.setSdlDeviceIndex(i == 0 ? -1 : -1);
            profile.getButtonBindings().clear();
        }
    }

    public boolean isAutoLan() {
        return autoLan;
    }

    public void setAutoLan(boolean autoLan) {
        this.autoLan = autoLan;
    }

    public List<PlayerInputProfile> getPlayerProfiles() {
        ensureDefaultProfiles();
        return playerProfiles;
    }

    public PlayerInputProfile getProfile(int playerIndex) {
        ensureDefaultProfiles();
        int clamped = Math.max(0, Math.min(MAX_PLAYERS - 1, playerIndex));
        return playerProfiles.get(clamped);
    }
}
