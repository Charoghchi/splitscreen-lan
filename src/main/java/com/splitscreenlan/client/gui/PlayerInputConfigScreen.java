package com.splitscreenlan.client.gui;

import com.haku.hakulib.input.SdlGamepadManager;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import com.splitscreenlan.compat.ClientGui;

/**
 * Compact per-player input configuration screen.
 * Only lists actually detected devices (Keyboard & Mouse + currently connected SDL controllers).
 */
public final class PlayerInputConfigScreen extends Screen {
    private final Screen parent;
    private final PlayerInputProfile profile;

    public PlayerInputConfigScreen(Screen parent, PlayerInputProfile profile) {
        super(Component.literal("Player " + (profile.getPlayerIndex() + 1) + " Controls"));
        this.parent = parent;
        this.profile = profile;
    }

    @Override
    protected void init() {
        SdlGamepadManager gamepadManager = SplitscreenLanClient.getInputRouter().getSdlGamepadManager();
        gamepadManager.refreshDevices();

        int centerX = this.width / 2;
        int buttonWidth = 220;
        int rowH = 20;
        int stepY = 24;
        int y = 36;

        // 0. Player Name (e.g. "P1", "Haku")
        EditBox nameBox = new EditBox(
                this.font,
                centerX - buttonWidth / 2,
                y,
                buttonWidth,
                rowH,
                Component.literal("Player Name")
        );
        nameBox.setMaxLength(16);
        nameBox.setValue(profile.getPlayerName() != null ? profile.getPlayerName() : ("P" + (profile.getPlayerIndex() + 1)));
        nameBox.setResponder(profile::setPlayerName);
        addRenderableWidget(nameBox);
        y += stepY;

        // 1. Detected Input Device selector
        addRenderableWidget(Button.builder(
                deviceLabel(gamepadManager),
                btn -> {
                    SplitscreenConfigScreen.cycleDetectedDevice(profile, gamepadManager);
                    rebuildWidgets();
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, rowH).build());
        y += stepY;

        // 2. Deadzone (only when an actual SDL controller is selected)
        if (profile.getDeviceType() == InputDeviceType.GAMEPAD_SDL
                && profile.getSdlDeviceIndex() >= 0
                && profile.getSdlDeviceIndex() < gamepadManager.getConnectedGamepads().size()) {
            addRenderableWidget(Button.builder(
                    deadzoneLabel(),
                    btn -> {
                        float next = profile.getDeadzone() + 0.05f;
                        if (next > 0.45f) {
                            next = 0.05f;
                        }
                        profile.setDeadzone(Math.round(next * 100.0f) / 100.0f);
                        btn.setMessage(deadzoneLabel());
                    }
            ).bounds(centerX - buttonWidth / 2, y, buttonWidth, rowH).build());
            y += stepY;
        }

        // 3. Look Sensitivity
        addRenderableWidget(Button.builder(
                sensitivityLabel(),
                btn -> {
                    float next = profile.getLookSensitivity() + 0.25f;
                    if (next > 3.0f) {
                        next = 0.25f;
                    }
                    profile.setLookSensitivity(Math.round(next * 100.0f) / 100.0f);
                    btn.setMessage(sensitivityLabel());
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, rowH).build());
        y += stepY;

        // 4. Invert Y
        addRenderableWidget(Button.builder(
                invertYLabel(),
                btn -> {
                    profile.setInvertY(!profile.isInvertY());
                    btn.setMessage(invertYLabel());
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, rowH).build());
        y += stepY;

        // Controller Button Remapping Screen
        addRenderableWidget(Button.builder(
                Component.literal("Controller Controls..."),
                btn -> {
                    if (this.minecraft != null) {
                        ClientGui.setScreen(this.minecraft, new ControllerBindingsScreen(this, profile));
                    }
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, rowH).build());

        // Done
        addRenderableWidget(Button.builder(
                CommonComponents.GUI_DONE,
                btn -> onClose()
        ).bounds(centerX - 100, this.height - 28, 200, rowH).build());
    }

    private Component deviceLabel(SdlGamepadManager manager) {
        return Component.literal("Input: " + SplitscreenConfigScreen.resolveActiveDeviceName(profile, manager));
    }

    private Component deadzoneLabel() {
        return Component.literal(String.format(Locale.ROOT, "Stick Deadzone: %.0f%%", profile.getDeadzone() * 100.0f));
    }

    private Component sensitivityLabel() {
        return Component.literal(String.format(Locale.ROOT, "Look Sensitivity: %.2fx", profile.getLookSensitivity()));
    }

    private Component invertYLabel() {
        return Component.literal("Invert Y-Axis: " + (profile.isInvertY() ? "ON" : "OFF"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(this.font, this.title, this.width / 2, 14, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        SplitscreenLanClient.getConfigManager().save();
        if (this.minecraft != null) {
            ClientGui.setScreen(this.minecraft, this.parent);
        }
    }
}
