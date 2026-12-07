package com.splitscreenlan.viewport;

/**
 * Supported split-screen layouts for 2 to 4 players.
 */
public enum LayoutMode {
    HORIZONTAL("layout.splitscreen-lan.horizontal"),
    VERTICAL("layout.splitscreen-lan.vertical"),
    GRID_2X2("layout.splitscreen-lan.grid_2x2"),
    FOCUS_TOP("layout.splitscreen-lan.focus_top"),
    FOCUS_LEFT("layout.splitscreen-lan.focus_left");

    private final String translationKey;

    LayoutMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public LayoutMode next() {
        LayoutMode[] values = values();
        return values[(this.ordinal() + 1) % values.length];
    }
}
