package com.splitscreenlan.client.render;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.client.ControllerJoinPromptManager;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.input.GamepadInputApplier;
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

        // Smooth per-frame (60/120/144+ FPS) Right Stick camera rotation
        GamepadInputApplier.applySmoothFrameLook(client, SplitscreenLanClient.getInputRouter());

        // 1. Console-style Controller Join Prompt (always visible when an unassigned controller presses a button)
        if (ControllerJoinPromptManager.hasActivePrompt()) {
            renderJoinPrompt(graphics, client, ControllerJoinPromptManager.getPendingDeviceName());
        } else if (ControllerJoinPromptManager.hasLaunchingBanner()) {
            renderLaunchingBanner(graphics, client, ControllerJoinPromptManager.getLaunchingPlayerName());
        }

        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (!config.isSplitscreenEnabled() || !config.isShowPlayerLabels()) {
            return;
        }

        int slotIndex = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        PlayerInputProfile profile = config.getProfile(slotIndex);
        String displayName = (profile.getPlayerName() != null && !profile.getPlayerName().isBlank())
                ? profile.getPlayerName()
                : ("P" + (slotIndex + 1));

        // Each player owns a colour, so a four-window setup is readable at a glance: the name sits
        // on a dark chip with a coloured edge, and the same colour can be matched to the settings
        // screen and the controller prompt.
        int accent = playercolor(slotIndex);
        int textWidth = client.font.width(displayName);
        int chipX = 4;
        int chipY = 4;
        int chipRight = chipX + 4 + textWidth + 6;
        int chipBottom = chipY + 12;
        graphics.fill(chipX, chipY, chipRight, chipBottom, 0x99101010);
        graphics.fill(chipX, chipY, chipX + 2, chipBottom, accent);
        graphics.text(client.font, Component.literal(displayName), chipX + 6, chipY + 2, accent, true);
    }

    /** Slot accent colours, tuned to stay readable on grass, stone and netherrack alike. */
    private static final int[] PLAYER_COLORS = {
            0xFF8BD450, // P1 sage
            0xFFFFC04D, // P2 saffron
            0xFF5FD3C4, // P3 teal
            0xFFF27A93  // P4 rose
    };

    private static int playercolor(int slotIndex) {
        return PLAYER_COLORS[Math.floorMod(slotIndex, PLAYER_COLORS.length)];
    }

    private static void renderJoinPrompt(GuiGraphicsExtractor graphics, Minecraft client, String deviceName) {
        int guiW = graphics.guiWidth();
        Component title = Component.translatable("prompt.splitscreen-lan.join_title", deviceName);
        boolean isPlayStation = isPlayStationController(deviceName);

        String yesText = "Yes";
        String noText = "No";
        int yesW = client.font.width(yesText);
        int noW = client.font.width(noText);

        // Layout: [11px icon] [4px] Yes   [16px gap]   [11px icon] [4px] No
        int actionsRowW = 11 + 4 + yesW + 16 + 11 + 4 + noW;
        int w = Math.max(client.font.width(title), actionsRowW) + 28;
        int h = 38;
        int x = (guiW - w) / 2;
        int y = 18;

        // Sleek dark panel with green top accent
        graphics.fill(x, y, x + w, y + h, 0xCC121212);
        graphics.fill(x, y, x + w, y + 1, 0xFF55FF55);
        graphics.centeredText(client.font, title, guiW / 2, y + 6, 0xFFFFFFFF);

        int rowX = (guiW - actionsRowW) / 2;
        int iconY = y + 20;
        int textY = y + 22;

        // Confirm icon (PS Blue Cross or Xbox Green A)
        if (isPlayStation) {
            drawPixelCrossIcon(graphics, rowX, iconY);
        } else {
            drawPixelButtonIcon(graphics, rowX, iconY, 0xFF2ECC71, "A");
        }
        graphics.text(client.font, Component.literal(yesText), rowX + 15, textY, 0xFFAAFFAA, true);

        // Cancel icon (PS Red Circle or Xbox Red B)
        int cancelX = rowX + 15 + yesW + 16;
        if (isPlayStation) {
            drawPixelCircleIcon(graphics, cancelX, iconY);
        } else {
            drawPixelButtonIcon(graphics, cancelX, iconY, 0xFFE74C3C, "B");
        }
        graphics.text(client.font, Component.literal(noText), cancelX + 15, textY, 0xFFFFAAAA, true);
    }

    private static boolean isPlayStationController(String name) {
        if (name == null) {
            return false;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("ps4") || lower.contains("ps5") || lower.contains("playstation")
                || lower.contains("dualshock") || lower.contains("dualsense") || lower.contains("wireless controller");
    }

    /**
     * Draws a crisp 11x11 pixel-art PlayStation Cross (X) button.
     */
    private static void drawPixelCrossIcon(GuiGraphicsExtractor g, int x, int y) {
        drawPixelCircleBase(g, x, y, 0xFF2C2C34, 0xFF5A5A66);
        int c = 0xFF66B2FF; // PlayStation Cross blue
        for (int i = 0; i < 5; i++) {
            g.fill(x + 3 + i, y + 3 + i, x + 4 + i, y + 4 + i, c);
            g.fill(x + 7 - i, y + 3 + i, x + 8 - i, y + 4 + i, c);
        }
    }

    /**
     * Draws a crisp 11x11 pixel-art PlayStation Circle (O) button.
     */
    private static void drawPixelCircleIcon(GuiGraphicsExtractor g, int x, int y) {
        drawPixelCircleBase(g, x, y, 0xFF2C2C34, 0xFF5A5A66);
        int c = 0xFFFF6B6B; // PlayStation Circle red
        g.fill(x + 4, y + 3, x + 7, y + 4, c);
        g.fill(x + 4, y + 7, x + 7, y + 8, c);
        g.fill(x + 3, y + 4, x + 4, y + 7, c);
        g.fill(x + 7, y + 4, x + 8, y + 7, c);
    }

    /**
     * Draws a crisp 11x11 pixel-art Xbox/Generic colored circular button (A / B).
     */
    private static void drawPixelButtonIcon(GuiGraphicsExtractor g, int x, int y, int fillColor, String letter) {
        drawPixelCircleBase(g, x, y, fillColor, 0xFF1A1A1A);
        int c = 0xFFFFFFFF;
        if ("A".equals(letter)) {
            g.fill(x + 5, y + 3, x + 6, y + 4, c);
            g.fill(x + 4, y + 4, x + 5, y + 8, c);
            g.fill(x + 6, y + 4, x + 7, y + 8, c);
            g.fill(x + 5, y + 6, x + 6, y + 7, c);
        } else {
            g.fill(x + 4, y + 3, x + 5, y + 8, c);
            g.fill(x + 5, y + 3, x + 7, y + 4, c);
            g.fill(x + 5, y + 5, x + 7, y + 6, c);
            g.fill(x + 5, y + 7, x + 7, y + 8, c);
            g.fill(x + 7, y + 4, x + 8, y + 5, c);
            g.fill(x + 7, y + 6, x + 8, y + 7, c);
        }
    }

    private static void renderLaunchingBanner(GuiGraphicsExtractor graphics, Minecraft client, String playerName) {
        int guiW = graphics.guiWidth();
        int dots = (int) ((System.currentTimeMillis() / 400L) % 4L);
        String dotStr = ".".repeat(dots);
        Component line1 = Component.literal("Joining " + playerName + dotStr);
        Component line2 = Component.literal("Please wait while the player window opens");

        int w1 = client.font.width(line1);
        int w2 = client.font.width(line2);
        int boxW = Math.max(w1, w2) + 24;
        int boxH = 34;
        int x = (guiW - boxW) / 2;
        int y = 14;

        graphics.fill(x - 1, y - 1, x + boxW + 1, y + boxH + 1, 0xCC55AAFF);
        graphics.fill(x, y, x + boxW, y + boxH, 0xCC121822);
        graphics.text(client.font, line1, guiW / 2 - w1 / 2, y + 6, 0xFFFFFFFF, true);
        graphics.text(client.font, line2, guiW / 2 - w2 / 2, y + 19, 0xFFAACCEE, true);
    }

    /**
     * Draws an 11x11 pixel-art rounded button base.
     */
    private static void drawPixelCircleBase(GuiGraphicsExtractor g, int x, int y, int fill, int border) {
        g.fill(x + 3, y, x + 8, y + 11, border);
        g.fill(x, y + 3, x + 11, y + 8, border);
        g.fill(x + 1, y + 1, x + 10, y + 10, border);
        g.fill(x + 3, y + 1, x + 8, y + 10, fill);
        g.fill(x + 1, y + 3, x + 10, y + 8, fill);
        g.fill(x + 2, y + 2, x + 9, y + 9, fill);
    }
}
