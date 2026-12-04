package com.splitscreenlan.client.render;

import com.splitscreenlan.SplitscreenLanClient;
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
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (!config.isSplitscreenEnabled() || !config.isPerViewportHud()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        int slotIndex = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        PlayerInputProfile profile = config.getProfile(slotIndex);

        String displayName = (profile.getPlayerName() != null && !profile.getPlayerName().isBlank())
                ? profile.getPlayerName()
                : ("P" + (slotIndex + 1));

        // Clean top-left player name with drop shadow (no bulky box)
        graphics.text(client.font, Component.literal(displayName), 6, 6, 0xFFFFFF, true);
    }
}
