package com.splitscreenlan.client.render;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.client.ControllerJoinPromptManager;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Renders a clean, minimal player label (e.g. "P1", "Haku") in the top-left corner
 * using Fabric API's HudElementRegistry (zero Mixin conflicts).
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
        Minecraft client = Minecraft.getInstance();

        // 1. Console-style Controller Join Prompt (always visible when an unassigned controller presses a button)
        if (ControllerJoinPromptManager.hasActivePrompt()) {
            renderJoinPrompt(graphics, client, ControllerJoinPromptManager.getPendingDeviceName());
        }

        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (!config.isSplitscreenEnabled() || !config.isPerViewportHud()) {
            return;
        }

        int slotIndex = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        PlayerInputProfile profile = config.getProfile(slotIndex);

        String displayName = (profile.getPlayerName() != null && !profile.getPlayerName().isBlank())
                ? profile.getPlayerName()
                : ("P" + (slotIndex + 1));

        // Clean top-left player name with drop shadow (no bulky box)
        graphics.text(client.font, Component.literal(displayName), 6, 6, 0xFFFFFFFF, true);
    }

    private static void renderJoinPrompt(GuiGraphicsExtractor graphics, Minecraft client, String deviceName) {
        int guiW = graphics.guiWidth();
        Component title = Component.translatable("prompt.splitscreen-lan.join_title", deviceName);
        Component actions = Component.translatable("prompt.splitscreen-lan.join_actions");

        int w = Math.max(client.font.width(title), client.font.width(actions)) + 24;
        int h = 34;
        int x = (guiW - w) / 2;
        int y = 18;

        graphics.fill(x, y, x + w, y + h, 0xCC121212);
        graphics.fill(x, y, x + w, y + 1, 0xFF55FF55);
        graphics.centeredText(client.font, title, guiW / 2, y + 6, 0xFFFFFFFF);
        graphics.centeredText(client.font, actions, guiW / 2, y + 19, 0xFFAAFFAA);
    }
}
