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
 * whenever Splitscreen is toggled, layout changes, or synced from Host via UDP.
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

        // Only tile windows when Splitscreen is enabled AND at least 2 instances are active
        if (!config.isSplitscreenEnabled() || udp.getActivePeerCount() == 0) {
            windowManager.restoreBorderedWindow(windowHandle);
            return;
        }

        SdlWindowLayoutManager.DisplayBounds bounds = windowManager.getPrimaryDisplayBounds();
        List<ViewportRect> viewports = SplitscreenLanClient.getViewportManager()
                .computeViewports(bounds.width(), bounds.height());

        int slot = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        int clampedSlot = Math.max(0, Math.min(viewports.size() - 1, slot));
        ViewportRect localRect = viewports.get(clampedSlot);

        // Offset by desktop usable origin (e.g. if taskbar is at top/left)
        ViewportRect screenRect = new ViewportRect(
                localRect.slotIndex(),
                bounds.x() + localRect.x(),
                bounds.y() + localRect.y(),
                localRect.width(),
                localRect.height()
        );

        windowManager.applyViewportWindow(windowHandle, screenRect, true);
    }
}
