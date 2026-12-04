package com.splitscreenlan.client.render;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.viewport.ViewportManager;
import com.splitscreenlan.viewport.ViewportRect;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Coordinates pixel-space viewport calculations and aspect-ratio correction
 * for multi-viewport rendering inside a single Minecraft window.
 */
public final class SplitscreenRenderCoordinator {
    private SplitscreenRenderCoordinator() {
    }

    /**
     * Computes framebuffer-space viewports matching the current window size.
     */
    public static List<ViewportRect> getFramebufferViewports(Minecraft client) {
        int fbWidth = client.getWindow().getWidth();
        int fbHeight = client.getWindow().getHeight();
        return SplitscreenLanClient.getViewportManager().computeViewports(fbWidth, fbHeight);
    }

    /**
     * Converts a top-left GUI-origin ViewportRect into OpenGL bottom-left Y coordinate.
     */
    public static int toGlY(ViewportRect rect, int framebufferHeight) {
        return Math.max(0, framebufferHeight - (rect.y() + rect.height()));
    }

    /**
     * Returns the aspect ratio to use for projection matrices.
     * When split-screen and aspect-ratio correction are enabled, returns the active viewport's aspect ratio;
     * otherwise falls back to the full framebuffer aspect ratio.
     */
    public static float getEffectiveAspectRatio(Minecraft client) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        ViewportManager manager = SplitscreenLanClient.getViewportManager();
        if (config.isSplitscreenEnabled() && config.isAspectRatioCorrection()) {
            ViewportRect active = manager.getActiveViewport();
            if (active != null && active.isValid()) {
                return active.aspectRatio();
            }
            List<ViewportRect> viewports = getFramebufferViewports(client);
            if (!viewports.isEmpty() && viewports.get(0).isValid()) {
                return viewports.get(0).aspectRatio();
            }
        }
        int fbW = client.getWindow().getWidth();
        int fbH = client.getWindow().getHeight();
        return fbH > 0 ? (float) fbW / (float) fbH : 1.0f;
    }
}
