package com.splitscreenlan.viewport;

/**
 * Immutable pixel-space viewport rectangle for one player's screen region.
 */
public record ViewportRect(int playerIndex, int x, int y, int width, int height) {

    public float aspectRatio() {
        return height > 0 ? (float) width / (float) height : 1.0f;
    }

    public boolean isValid() {
        return width > 0 && height > 0;
    }
}
