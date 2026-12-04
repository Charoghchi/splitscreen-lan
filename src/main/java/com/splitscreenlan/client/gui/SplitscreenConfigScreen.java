package com.splitscreenlan.client.gui;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.viewport.LayoutMode;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * In-game configuration screen for Splitscreen LAN.
 * Targets Minecraft 26.3 render-state extractor pipeline (GuiGraphicsExtractor / extractRenderState).
 */
public final class SplitscreenConfigScreen extends Screen {
    private final Screen parent;
    private final SplitscreenConfig config;

    public SplitscreenConfigScreen(Screen parent) {
        super(Component.translatable("screen.splitscreen-lan.config.title"));
        this.parent = parent;
        this.config = SplitscreenLanClient.getConfig();
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int y = 36;
        int buttonWidth = 220;
        int buttonHeight = 20;
        int spacing = 24;

        // 1. Toggle Splitscreen
        addRenderableWidget(Button.builder(
                Component.literal("Splitscreen: " + (config.isSplitscreenEnabled() ? "ON" : "OFF")),
                btn -> {
                    config.setSplitscreenEnabled(!config.isSplitscreenEnabled());
                    btn.setMessage(Component.literal("Splitscreen: " + (config.isSplitscreenEnabled() ? "ON" : "OFF")));
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight).build());
        y += spacing;

        // 2. Player Count (2..4)
        addRenderableWidget(Button.builder(
                Component.translatable("option.splitscreen-lan.player_count", config.getPlayerCount()),
                btn -> {
                    int next = config.getPlayerCount() + 1;
                    if (next > SplitscreenConfig.MAX_PLAYERS) {
                        next = SplitscreenConfig.MIN_PLAYERS;
                    }
                    config.setPlayerCount(next);
                    rebuildWidgets();
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight).build());
        y += spacing;

        // 3. Layout Mode
        addRenderableWidget(Button.builder(
                layoutLabel(config.getLayoutMode()),
                btn -> {
                    LayoutMode next = config.getLayoutMode().next();
                    config.setLayoutMode(next);
                    btn.setMessage(layoutLabel(next));
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight).build());
        y += spacing;

        // 4. Aspect Ratio & Per-Viewport HUD toggles side by side
        int halfWidth = (buttonWidth - 6) / 2;
        addRenderableWidget(Button.builder(
                Component.literal("Aspect Fix: " + (config.isAspectRatioCorrection() ? "ON" : "OFF")),
                btn -> {
                    config.setAspectRatioCorrection(!config.isAspectRatioCorrection());
                    btn.setMessage(Component.literal("Aspect Fix: " + (config.isAspectRatioCorrection() ? "ON" : "OFF")));
                }
        ).bounds(centerX - buttonWidth / 2, y, halfWidth, buttonHeight).build());

        addRenderableWidget(Button.builder(
                Component.literal("Per-HUD: " + (config.isPerViewportHud() ? "ON" : "OFF")),
                btn -> {
                    config.setPerViewportHud(!config.isPerViewportHud());
                    btn.setMessage(Component.literal("Per-HUD: " + (config.isPerViewportHud() ? "ON" : "OFF")));
                }
        ).bounds(centerX - buttonWidth / 2 + halfWidth + 6, y, halfWidth, buttonHeight).build());
        y += spacing + 6;

        // 5. Per-Player Input Device selectors (Players 1..N) + Configure button
        int playerCount = config.getPlayerCount();
        int configBtnWidth = 54;
        int mainBtnWidth = buttonWidth - configBtnWidth - 4;
        for (int i = 0; i < playerCount; i++) {
            final int playerIdx = i;
            PlayerInputProfile profile = config.getProfile(playerIdx);
            addRenderableWidget(Button.builder(
                    playerInputLabel(playerIdx, profile.getDeviceType()),
                    btn -> {
                        InputDeviceType nextType = nextDeviceType(profile.getDeviceType());
                        profile.setDeviceType(nextType);
                        btn.setMessage(playerInputLabel(playerIdx, nextType));
                    }
            ).bounds(centerX - buttonWidth / 2, y, mainBtnWidth, buttonHeight).build());

            addRenderableWidget(Button.builder(
                    Component.literal("Edit..."),
                    btn -> {
                        if (this.minecraft != null) {
                            this.minecraft.gui.setScreen(new PlayerInputConfigScreen(this, profile));
                        }
                    }
            ).bounds(centerX - buttonWidth / 2 + mainBtnWidth + 4, y, configBtnWidth, buttonHeight).build());
            y += spacing;
        }

        // Done / Save button
        addRenderableWidget(Button.builder(
                CommonComponents.GUI_DONE,
                btn -> onClose()
        ).bounds(centerX - 100, this.height - 28, 200, buttonHeight).build());
    }

    private static Component layoutLabel(LayoutMode mode) {
        return Component.translatable(
                "option.splitscreen-lan.layout",
                Component.translatable(mode.getTranslationKey())
        );
    }

    private static Component playerInputLabel(int playerIndex, InputDeviceType type) {
        return Component.translatable(
                "option.splitscreen-lan.input_device",
                playerIndex + 1,
                Component.translatable(type.getTranslationKey())
        );
    }

    private static InputDeviceType nextDeviceType(InputDeviceType current) {
        InputDeviceType[] values = InputDeviceType.values();
        return values[(current.ordinal() + 1) % values.length];
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(this.font, this.title, this.width / 2, 14, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        SplitscreenLanClient.getConfigManager().save();
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }
}
