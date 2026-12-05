package com.splitscreenlan.client;

import com.haku.hakulib.HakuLib;
import com.haku.hakulib.viewport.ViewportRect;
import com.haku.hakulib.window.SdlWindowLayoutManager;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Applies live Borderless window tiling for this instance's assigned slot (P1..P4)
 * ONLY when 2+ split-screen players are active, and automatically restores full bordered
 * window size when returning to Singleplayer.
 */
public final class SplitscreenWindowController {
    private SplitscreenWindowController() {
    }

    public static void syncWindowLayout(Minecraft client) {
        if (client == null || client.getWindow() == null) {
            return;
        }

        long windowHandle = client.getWindow().handle();
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        SdlWindowLayoutManager windowManager = HakuLib.getWindowLayoutManager();
        var udp = SplitscreenLanClient.getSessionManager().getUdpCoordinator();

        if (!config.isSplitscreenEnabled() || udp.getActivePeerCount() == 0) {
            windowManager.restoreBorderedWindow(windowHandle);
            return;
        }

        SdlWindowLayoutManager.DisplayBounds bounds = windowManager.getPrimaryDisplayBounds();
        List<ViewportRect> viewports = SplitscreenLanClient.getViewportManager()
                .computeViewports(bounds.width(), bounds.height());

        int slot = udp.getAssignedSlot();
        int clampedSlot = Math.max(0, Math.min(viewports.size() - 1, slot));
        ViewportRect localRect = viewports.get(clampedSlot);

        int gap = config.getWindowGapPx();
        ViewportRect screenRect = new ViewportRect(
                localRect.slotIndex(),
                bounds.x() + localRect.x() + gap,
                bounds.y() + localRect.y() + gap,
                Math.max(320, localRect.width() - gap * 2),
                Math.max(240, localRect.height() - gap * 2)
        );

        windowManager.applyViewportWindow(windowHandle, screenRect, true);
    }
}
