package com.splitscreenlan.client.render;

/**
 * One accent colour per player slot, used everywhere a player is named: the in-game name chip,
 * the per-player rows in the settings screen, and the controller join prompt.
 *
 * <p>The palette is picked to stay readable on grass, stone and netherrack, and to stay
 * distinguishable from each other at a glance even on a small window.</p>
 */
public final class PlayerColors {

    private static final int[] PALETTE = {
            0xFF8BD450, // P1 sage
            0xFFFFC04D, // P2 saffron
            0xFF5FD3C4, // P3 teal
            0xFFF27A93  // P4 rose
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
