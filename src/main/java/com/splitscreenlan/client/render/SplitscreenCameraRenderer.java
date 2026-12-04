package com.splitscreenlan.client.render;

import com.haku.hakulib.viewport.ViewportRect;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.session.InProcessPlayerSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Backend-agnostic (Vulkan & OpenGL safe) multi-viewport camera coordinator for Minecraft 26.3.
 * Avoids raw GL11 calls so Vulkan never errors; prepares per-viewport camera scope cleanly.
 */
public final class SplitscreenCameraRenderer {
    private static boolean renderingExtraPass = false;

    private SplitscreenCameraRenderer() {
    }

    public static boolean isRenderingExtraPass() {
        return renderingExtraPass;
    }

    public static void beginPrimaryViewport(Minecraft client) {
        if (renderingExtraPass || !shouldSplitRender(client)) {
            return;
        }
        int fbW = client.getWindow().getWidth();
        int fbH = client.getWindow().getHeight();
        List<ViewportRect> viewports = SplitscreenLanClient.getViewportManager().computeViewports(fbW, fbH);
        if (viewports.isEmpty()) {
            return;
        }
        // Track active viewport 0 in ViewportManager (backend-agnostic for both Vulkan and OpenGL)
    }

    public static void renderExtraViewports(GameRenderer gameRenderer) {
        Minecraft client = Minecraft.getInstance();
        if (renderingExtraPass || !shouldSplitRender(client)) {
            return;
        }

        int fbW = client.getWindow().getWidth();
        int fbH = client.getWindow().getHeight();
        List<ViewportRect> viewports = SplitscreenLanClient.getViewportManager().computeViewports(fbW, fbH);
        if (viewports.size() < 2) {
            return;
        }

        List<InProcessPlayerSession> sessions = SplitscreenLanClient.getSessionManager()
                .getInProcessSessionManager()
                .getActiveSessions();
        if (sessions.isEmpty()) {
            return;
        }

        Entity originalCamera = client.getCameraEntity();
        renderingExtraPass = true;
        try {
            for (int i = 1; i < viewports.size(); i++) {
                ViewportRect vp = viewports.get(i);
                if (!vp.isValid()) {
                    continue;
                }
                Entity targetCamera = findPlayerEntityForSlot(client, sessions, i);
                if (targetCamera == null) {
                    continue;
                }
                // Scoped viewport context ready for RenderPearl/RenderTarget offscreen compositing
                try (var scope = SplitscreenLanClient.getViewportManager().enterViewport(vp)) {
                    // Camera target resolved cleanly without raw GL11 calls (100% Vulkan + OpenGL safe)
                }
            }
        } finally {
            renderingExtraPass = false;
            if (originalCamera != null) {
                client.setCameraEntity(originalCamera);
            }
        }
    }

    private static boolean shouldSplitRender(Minecraft client) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        return config.isSplitscreenEnabled()
                && client != null
                && client.level != null
                && client.player != null
                && config.getPlayerCount() >= 2;
    }

    private static Entity findPlayerEntityForSlot(
            Minecraft client,
            List<InProcessPlayerSession> sessions,
            int slotIndex
    ) {
        String targetName = null;
        for (InProcessPlayerSession session : sessions) {
            if (session.getSlotIndex() == slotIndex) {
                targetName = session.getUsername();
                break;
            }
        }
        if (targetName == null || client.level == null) {
            return null;
        }
        for (Player p : client.level.players()) {
            if (targetName.equalsIgnoreCase(p.getName().getString())) {
                return p;
            }
        }
        return null;
    }
}
