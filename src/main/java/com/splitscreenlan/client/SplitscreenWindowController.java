package com.splitscreenlan.client;

import com.haku.hakulib.HakuLib;
import com.haku.hakulib.viewport.ViewportRect;
import com.haku.hakulib.window.SdlWindowLayoutManager;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Applies borderless window tiling for this instance's assigned slot (P1..P4).
 *
 * <p>Every instance owns exactly one window and one SDL handle, so each process tiles itself; the
 * instances stay attached to each other by reacting to the same peer signals. Whenever a window is
 * opened or closed, the peer count changes and every surviving instance re-tiles within the settle
 * window below, which is what keeps the arrangement glued together without locking the window down
 * for the rest of the session.</p>
 */
public final class SplitscreenWindowController {

    /**
     * Ticks a layout is re-applied after something changed. A freshly launched guest window is not
     * ready to be positioned on the same tick the peer becomes visible, so the first application is
     * repeated a few times until the window has settled.
     */
    private static final int SETTLE_TICKS = 8;

    /** How long a window may stay displaced before it is pulled back into the tiling. */
    private static final int DRIFT_GRACE_TICKS = 40;
    /** Position/size difference, in pixels, that still counts as "in place". */
    private static final int DRIFT_TOLERANCE_PX = 6;

    private static String appliedSignature = null;
    private static int settleTicks = 0;
    private static boolean tiling = false;
    private static int[] lastTarget = null;
    private static int driftTicks = 0;

    private SplitscreenWindowController() {
    }

    /**
     * Forces an immediate layout pass (used by keybinds and the settings screen).
     */
    public static void syncWindowLayout(Minecraft client) {
        appliedSignature = computeSignature();
        settleTicks = SETTLE_TICKS;
        applyLayout(client);
    }

    /**
     * Cheap per-tick check: as soon as the tiling inputs change, the window is re-placed.
     */
    public static void tick(Minecraft client) {
        if (client == null || client.getWindow() == null) {
            return;
        }
        String signature = computeSignature();
        if (!signature.equals(appliedSignature)) {
            appliedSignature = signature;
            settleTicks = SETTLE_TICKS;
        }
        if (settleTicks > 0) {
            settleTicks--;
            applyLayout(client);
            return;
        }

        // The window stays movable on purpose, but the arrangement should heal itself: if it has
        // been dragged or resized and nobody puts it back, pull it into its slot again.
        if (tiling && hasDrifted(client)) {
            if (++driftTicks >= DRIFT_GRACE_TICKS) {
                driftTicks = 0;
                applyLayout(client);
            }
        } else {
            driftTicks = 0;
        }
    }

    private static boolean hasDrifted(Minecraft client) {
        if (lastTarget == null || client == null || client.getWindow() == null) {
            return false;
        }
        int[] actual = HakuLib.getWindowLayoutManager().readWindowBounds(client.getWindow().handle());
        if (actual == null) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            if (Math.abs(actual[i] - lastTarget[i]) > DRIFT_TOLERANCE_PX) {
                return true;
            }
        }
        return false;
    }

    private static String computeSignature() {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        var udp = SplitscreenLanClient.getSessionManager().getUdpCoordinator();
        SdlWindowLayoutManager.DisplayBounds bounds = HakuLib.getWindowLayoutManager().getPrimaryDisplayBounds();
        return config.isSplitscreenEnabled()
                + "|" + udp.getActivePeerCount()
                + "|" + udp.getAssignedSlot()
                + "|" + config.getPlayerCount()
                + "|" + config.getLayoutMode().name()
                + "|" + config.getWindowGapPx()
                + "|" + bounds.x() + "x" + bounds.y() + "x" + bounds.width() + "x" + bounds.height();
    }

    private static void applyLayout(Minecraft client) {
        if (client == null || client.getWindow() == null) {
            return;
        }

        long windowHandle = client.getWindow().handle();
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        SdlWindowLayoutManager windowManager = HakuLib.getWindowLayoutManager();
        var udp = SplitscreenLanClient.getSessionManager().getUdpCoordinator();

        boolean shouldTile = config.isSplitscreenEnabled() && udp.getActivePeerCount() > 0;
        if (!shouldTile) {
            if (tiling) {
                windowManager.restoreBorderedWindow(windowHandle);
                tiling = false;
                lastTarget = null;
                driftTicks = 0;
            }
            return;
        }

        // Full display bounds, taskbar included, so the tiled windows cover the whole screen.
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

        if (windowManager.applyViewportWindow(windowHandle, screenRect, true)) {
            tiling = true;
            driftTicks = 0;
            lastTarget = new int[]{screenRect.x(), screenRect.y(), screenRect.width(), screenRect.height()};
        }
    }
}
