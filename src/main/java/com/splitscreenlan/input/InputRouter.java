package com.splitscreenlan.input;

import com.haku.hakulib.HakuLib;
import com.haku.hakulib.input.InputState;
import com.haku.hakulib.input.SdlGamepadManager;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;

/**
 * Routes Keyboard/Mouse and HakuLib SDL3 Controller inputs to individual player slots.
 */
public final class InputRouter {
    private final SplitscreenConfig config;
    private final InputState[] playerStates;

    public InputRouter(SplitscreenConfig config) {
        this.config = config;
        this.playerStates = new InputState[SplitscreenConfig.MAX_PLAYERS];
        for (int i = 0; i < playerStates.length; i++) {
            playerStates[i] = new InputState();
        }
    }

    public SdlGamepadManager getSdlGamepadManager() {
        return HakuLib.getGamepadManager();
    }

    public InputState getState(int playerIndex) {
        int clamped = Math.max(0, Math.min(SplitscreenConfig.MAX_PLAYERS - 1, playerIndex));
        return playerStates[clamped];
    }

    public PlayerInputProfile getProfile(int playerIndex) {
        return config.getProfile(playerIndex);
    }

    public void pollAll() {
        if (!config.isSplitscreenEnabled()) {
            return;
        }
        int count = config.getPlayerCount();
        for (int i = 0; i < count; i++) {
            PlayerInputProfile profile = config.getProfile(i);
            InputState state = playerStates[i];
            switch (profile.getDeviceType()) {
                case KEYBOARD_MOUSE -> {
                    // Vanilla keyboard/mouse handled natively for assigned slot
                }
                case GAMEPAD_SDL -> HakuLib.getGamepadManager().pollDevice(
                        profile.getSdlDeviceIndex(),
                        profile.getDeadzone(),
                        profile.getLookSensitivity(),
                        profile.isInvertY(),
                        state
                );
                case UNASSIGNED -> state.clearAll();
            }
        }
    }
}
