package com.haku.hakulib.viewport;

/**
 * Immutable pixel-space viewport rectangle.
 */
public record ViewportRect(int slotIndex, int x, int y, int width, int height) {

    public int playerIndex() {
        return slotIndex;
    }

    public float aspectRatio() {
        return height > 0 ? (float) width / (float) height : 1.0f;
    }

    public boolean isValid() {
        return width > 0 && height > 0;
    }
}
