package com.splitscreenlan.config;

/**
 * Input device categories assignable to any player slot (1..4).
 */
public enum InputDeviceType {
    KEYBOARD_MOUSE("input.splitscreen-lan.keyboard_mouse"),
    GAMEPAD_SDL("input.splitscreen-lan.gamepad_sdl"),
    UNASSIGNED("input.splitscreen-lan.unassigned");

    private final String translationKey;

    InputDeviceType(String translationKey) {
        this.translationKey = translationKey;
    }

    public String getTranslationKey() {
        return translationKey;
    }
}
