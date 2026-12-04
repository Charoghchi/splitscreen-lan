package com.splitscreenlan.input;

import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;

/**
 * Routes Keyboard/Mouse and SDL Controller inputs to individual player slots.
 * Each player slot owns an independent InputState so no global keybinding state is corrupted.
 */
public final class InputRouter {
    private final SplitscreenConfig config;
    private final InputState[] playerStates;
    private final SdlGamepadManager sdlGamepadManager;

    public InputRouter(SplitscreenConfig config) {
        this.config = config;
        this.playerStates = new InputState[SplitscreenConfig.MAX_PLAYERS];
        for (int i = 0; i < playerStates.length; i++) {
            playerStates[i] = new InputState();
        }
        this.sdlGamepadManager = new SdlGamepadManager();
        this.sdlGamepadManager.initialize();
    }

    public SdlGamepadManager getSdlGamepadManager() {
        return sdlGamepadManager;
    }

    public InputState getState(int playerIndex) {
        int clamped = Math.max(0, Math.min(SplitscreenConfig.MAX_PLAYERS - 1, playerIndex));
        return playerStates[clamped];
    }

    public PlayerInputProfile getProfile(int playerIndex) {
        return config.getProfile(playerIndex);
    }

    /**
     * Polls all active player input devices once per client frame/tick.
     * SDL gamepad polling and keyboard/mouse routing will be hooked here in Phase 3.
     */
    public void pollAll() {
        if (!config.isSplitscreenEnabled()) {
            return;
        }
        int count = config.getPlayerCount();
        for (int i = 0; i < count; i++) {
            PlayerInputProfile profile = config.getProfile(i);
            InputState state = playerStates[i];
            switch (profile.getDeviceType()) {
                case KEYBOARD_MOUSE -> pollKeyboardMouse(i, profile, state);
                case GAMEPAD_SDL -> pollSdlGamepad(i, profile, state);
                case UNASSIGNED -> state.clearAll();
            }
        }
    }

    private void pollKeyboardMouse(int playerIndex, PlayerInputProfile profile, InputState state) {
        // Phase 3: bind Keyboard/Mouse events for the assigned player slot
    }

    private void pollSdlGamepad(int playerIndex, PlayerInputProfile profile, InputState state) {
        sdlGamepadManager.pollForPlayer(profile, state);
    }
}
