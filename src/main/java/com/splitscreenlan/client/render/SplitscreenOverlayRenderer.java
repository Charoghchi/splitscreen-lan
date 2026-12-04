package com.splitscreenlan.client.render;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.viewport.ViewportRect;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Renders split-screen viewport borders and per-viewport player badges
 * using Fabric API's HudElementRegistry (zero Mixin conflicts with other HUD mods).
 */
public final class SplitscreenOverlayRenderer {
    private static final Identifier OVERLAY_ID = Identifier.fromNamespaceAndPath(
            SplitscreenLanClient.MOD_ID,
            "viewport_overlay"
    );

    private SplitscreenOverlayRenderer() {
    }

    public static void register() {
        HudElementRegistry.addLast(OVERLAY_ID, SplitscreenOverlayRenderer::render);
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (!config.isSplitscreenEnabled()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        List<ViewportRect> viewports = SplitscreenLanClient.getViewportManager().computeViewports(width, height);

        int borderColor = 0xAA000000;
        int accentColor = 0xCCFFFFFF;

        for (ViewportRect vp : viewports) {
            if (!vp.isValid()) {
                continue;
            }

            // Draw subtle 1px border around each viewport region
            graphics.fill(vp.x(), vp.y(), vp.x() + vp.width(), vp.y() + 1, borderColor);
            graphics.fill(vp.x(), vp.y() + vp.height() - 1, vp.x() + vp.width(), vp.y() + vp.height(), borderColor);
            graphics.fill(vp.x(), vp.y(), vp.x() + 1, vp.y() + vp.height(), borderColor);
            graphics.fill(vp.x() + vp.width() - 1, vp.y(), vp.x() + vp.width(), vp.y() + vp.height(), borderColor);

            // Draw compact player + input badge in top-left corner of each viewport
            if (config.isPerViewportHud()) {
                PlayerInputProfile profile = config.getProfile(vp.playerIndex());
                String lanTag = (vp.playerIndex() == 0 && SplitscreenLanClient.getSessionManager().getLanBridge().isLanReady())
                        ? " • LAN:" + SplitscreenLanClient.getSessionManager().getLanBridge().getLanPort()
                        : "";
                String badge = "P" + (vp.playerIndex() + 1) + " • " + shortDeviceTag(profile) + lanTag;
                int badgeX = vp.x() + 6;
                int badgeY = vp.y() + 6;
                int textWidth = client.font.width(badge);
                graphics.fill(badgeX - 3, badgeY - 2, badgeX + textWidth + 3, badgeY + 10, 0x88000000);
                graphics.text(client.font, Component.literal(badge), badgeX, badgeY, accentColor, true);
            }
        }
    }

    private static String shortDeviceTag(PlayerInputProfile profile) {
        return switch (profile.getDeviceType()) {
            case KEYBOARD_MOUSE -> "KB/M";
            case GAMEPAD_SDL -> "SDL#" + (Math.max(0, profile.getSdlDeviceIndex()) + 1);
            case UNASSIGNED -> "OFF";
        };
    }
}
