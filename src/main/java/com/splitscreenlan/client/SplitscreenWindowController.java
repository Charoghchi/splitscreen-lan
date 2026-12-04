package com.splitscreenlan.client;

import net.minecraft.client.Minecraft;

/**
 * Single-window mode: the main Minecraft window stays at its full normal size,
 * and all 2-4 player viewports render inside this single window.
 */
public final class SplitscreenWindowController {
    private SplitscreenWindowController() {
    }

    public static void syncWindowLayout(Minecraft client) {
        // Single-window split-screen does not shrink or reposition the OS window.
    }
}
