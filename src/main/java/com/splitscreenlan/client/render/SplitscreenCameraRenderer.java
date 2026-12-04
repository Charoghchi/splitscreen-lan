package com.splitscreenlan.client.render;

import com.haku.hakulib.viewport.ViewportRect;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.session.InProcessPlayerSession;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Renders 2 to 4 player cameras inside a SINGLE Minecraft window using scoped GL viewport/scissor
 * and try/finally camera entity restoration (zero-conflict design for large modpacks).
 */
public final class SplitscreenCameraRenderer {
    private static boolean renderingExtraPass = false;

    private SplitscreenCameraRenderer() {
    }

    public static boolean isRenderingExtraPass() {
        return renderingExtraPass;
    }

    /**
     * Restricts the primary renderLevel pass to Viewport 0 (P1) when split-screen is active.
     */
    public static void beginPrimaryViewport(Minecraft client) {
        if (renderingExtraPass || !shouldSplitRender(client)) {
            return;
        }
        int fbW = client.getWindow().getWidth();
        int fbH = client.getWindow().getHeight();
        List<ViewportRect> viewports = SplitscreenLanClient.getViewportManager().computeViewports(fbW, fbH);
        if (viewports.size() < 2) {
            return;
        }
        applyGlViewport(viewports.get(0), fbH);
    }

    /**
     * Renders Viewports 1..N (P2..P4) into their respective regions of the single window,
     * then cleanly restores the full framebuffer viewport and original camera entity.
     */
    public static void renderExtraViewports(GameRenderer gameRenderer, DeltaTracker deltaTracker) {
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

        Entity originalCamera = client.getCameraEntity();
        List<InProcessPlayerSession> sessions = SplitscreenLanClient.getSessionManager()
                .getInProcessSessionManager()
                .getActiveSessions();

        renderingExtraPass = true;
        try {
            for (int i = 1; i < viewports.size(); i++) {
                ViewportRect vp = viewports.get(i);
                if (!vp.isValid()) {
                    continue;
                }

                Entity targetCamera = findPlayerEntityForSlot(client, sessions, i);
                if (targetCamera == null) {
                    targetCamera = originalCamera;
                }

                applyGlViewport(vp, fbH);
                try (var scope = SplitscreenLanClient.getViewportManager().enterViewport(vp)) {
                    if (targetCamera != null) {
                        client.setCameraEntity(targetCamera);
                    }
                    gameRenderer.renderLevel(deltaTracker);
                }
            }
        } finally {
            renderingExtraPass = false;
            if (originalCamera != null) {
                client.setCameraEntity(originalCamera);
            }
            // Always restore full-window viewport & disable scissor for HUD and other mods
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glViewport(0, 0, fbW, fbH);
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

    private static void applyGlViewport(ViewportRect vp, int fbHeight) {
        int glY = SplitscreenRenderCoordinator.toGlY(vp, fbHeight);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(vp.x(), glY, vp.width(), vp.height());
        GL11.glViewport(vp.x(), glY, vp.width(), vp.height());
    }
}
