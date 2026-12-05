package com.splitscreenlan.client.render;

import com.haku.hakulib.viewport.ViewportRect;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.session.InProcessPlayerSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Backend-agnostic (Vulkan & OpenGL) single-window multi-viewport renderer for Minecraft 26.3.
 * Renders each extra player's camera into a dedicated TextureTarget and copies it into their
 * viewport region on the main RenderTarget via Blaze3D's CommandEncoder.
 */
public final class SplitscreenCameraRenderer {
    private static boolean renderingExtraPass = false;
    private static boolean loggedRenderError = false;
    private static RenderTarget activeOffscreenTarget = null;
    private static final TextureTarget[] EXTRA_TARGETS = new TextureTarget[SplitscreenConfig.MAX_PLAYERS];
    private static final int[] TARGET_WIDTHS = new int[SplitscreenConfig.MAX_PLAYERS];
    private static final int[] TARGET_HEIGHTS = new int[SplitscreenConfig.MAX_PLAYERS];

    private SplitscreenCameraRenderer() {
    }

    public static boolean isRenderingExtraPass() {
        return renderingExtraPass;
    }

    public static RenderTarget getActiveOffscreenTarget() {
        return activeOffscreenTarget;
    }

    public static void beginPrimaryViewport(Minecraft client) {
        // Primary player renders into the main RenderTarget normally (zero conflict with other mods)
    }

    public static void renderExtraViewports(GameRenderer gameRenderer) {
        Minecraft client = Minecraft.getInstance();
        if (renderingExtraPass || !shouldSplitRender(client)) {
            return;
        }

        RenderTarget mainTarget = gameRenderer.mainRenderTarget();
        if (mainTarget == null) {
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

                TextureTarget offscreen = getOrCreateTarget(i, vp.width(), vp.height());
                if (offscreen == null) {
                    continue;
                }

                try (var scope = SplitscreenLanClient.getViewportManager().enterViewport(vp)) {
                    activeOffscreenTarget = offscreen;
                    client.setCameraEntity(targetCamera);
                    gameRenderer.renderLevel();
                } finally {
                    activeOffscreenTarget = null;
                    client.setCameraEntity(originalCamera);
                }

                // Blit / copy offscreen player camera texture into their viewport region on mainTarget
                copyToMainTarget(offscreen, mainTarget, vp);
            }
        } catch (Throwable t) {
            if (!loggedRenderError) {
                loggedRenderError = true;
                SplitscreenLanClient.LOGGER.error("Splitscreen extra viewport render error: {}", t.getMessage(), t);
            }
        } finally {
            renderingExtraPass = false;
            activeOffscreenTarget = null;
            if (originalCamera != null) {
                client.setCameraEntity(originalCamera);
            }
        }
    }

    private static TextureTarget getOrCreateTarget(int slotIndex, int width, int height) {
        if (slotIndex < 0 || slotIndex >= EXTRA_TARGETS.length || width <= 0 || height <= 0) {
            return null;
        }
        TextureTarget existing = EXTRA_TARGETS[slotIndex];
        if (existing != null && TARGET_WIDTHS[slotIndex] == width && TARGET_HEIGHTS[slotIndex] == height) {
            return existing;
        }
        if (existing != null) {
            try {
                existing.destroyBuffers();
            } catch (Throwable ignored) {
            }
        }
        TextureTarget created = createTextureTarget("splitscreen_p" + (slotIndex + 1), width, height);
        EXTRA_TARGETS[slotIndex] = created;
        TARGET_WIDTHS[slotIndex] = width;
        TARGET_HEIGHTS[slotIndex] = height;
        return created;
    }

    private static TextureTarget createTextureTarget(String label, int width, int height) {
        try {
            for (var ctor : TextureTarget.class.getConstructors()) {
                Class<?>[] params = ctor.getParameterTypes();
                if (params.length == 4 && params[0] == String.class) {
                    return (TextureTarget) ctor.newInstance(label, width, height, true);
                }
                if (params.length == 5 && params[0] == String.class) {
                    return (TextureTarget) ctor.newInstance(label, width, height, true, false);
                }
                if (params.length == 3 && params[0] == int.class) {
                    return (TextureTarget) ctor.newInstance(width, height, true);
                }
            }
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.warn("Failed to create TextureTarget: {}", t.getMessage());
        }
        return null;
    }

    private static void copyToMainTarget(TextureTarget src, RenderTarget dst, ViewportRect vp) {
        Object srcTex = src.getColorTexture();
        Object dstTex = dst.getColorTexture();
        if (srcTex == null || dstTex == null) {
            return;
        }
        int copyW = Math.min(vp.width(), Math.max(0, Minecraft.getInstance().getWindow().getWidth() - vp.x()));
        int copyH = Math.min(vp.height(), Math.max(0, Minecraft.getInstance().getWindow().getHeight() - vp.y()));
        if (copyW <= 0 || copyH <= 0) {
            return;
        }
        int dstH = Minecraft.getInstance().getWindow().getHeight();
        int destY = Math.max(0, dstH - (vp.y() + copyH));
        try {
            Object device = RenderSystem.class.getMethod("getDevice").invoke(null);
            Object encoder = device.getClass().getMethod("createCommandEncoder").invoke(device);
            for (Method m : encoder.getClass().getMethods()) {
                if ("copyTextureToTexture".equals(m.getName()) && m.getParameterCount() == 10) {
                    // copyTextureToTexture(src, dst, mip, dstX, dstY, srcX, srcY, w, h, aspect/mask)
                    Class<?> lastParam = m.getParameterTypes()[9];
                    Object lastArg = (lastParam == int.class) ? 1 : null;
                    if (lastParam.isEnum() && lastParam.getEnumConstants().length > 0) {
                        lastArg = lastParam.getEnumConstants()[0];
                    }
                    m.invoke(encoder, srcTex, dstTex, 0, vp.x(), destY, 0, 0, copyW, copyH, lastArg);
                    return;
                } else if ("copyTextureToTexture".equals(m.getName()) && m.getParameterCount() == 9) {
                    m.invoke(encoder, srcTex, dstTex, 0, vp.x(), destY, 0, 0, copyW, copyH);
                    return;
                }
            }
        } catch (Throwable t) {
            if (!loggedRenderError) {
                loggedRenderError = true;
                SplitscreenLanClient.LOGGER.error("CommandEncoder copyTextureToTexture error: {}", t.getMessage(), t);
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
