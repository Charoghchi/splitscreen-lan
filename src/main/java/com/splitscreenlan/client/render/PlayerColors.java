package com.splitscreenlan.client.render;

/**
 * One accent colour per player slot, used everywhere a player is named: the in-game name chip,
 * the per-player rows in the settings screen, and the controller join prompt.
 *
 * <p>Red, blue, green and yellow, one per slot, lifted a step brighter than the pure hues so
 * they stay readable on the dark name chip and do not blur into grass or netherrack.</p>
 */
public final class PlayerColors {

    private static final int[] PALETTE = {
            0xFFF2554D, // P1 red
            0xFF5AA0FF, // P2 blue
            0xFF86E06A, // P3 green
            0xFFFFD84D  // P4 yellow
    };

    private PlayerColors() {
    }

    /**
     * Accent colour for a player slot (0-based), wrapping for safety.
     */
    public static int accent(int slotIndex) {
        return PALETTE[Math.floorMod(slotIndex, PALETTE.length)];
    }

    /**
     * Same colour at reduced opacity, for panel edges and backgrounds.
     */
    public static int soft(int slotIndex, int alpha) {
        return (accent(slotIndex) & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
