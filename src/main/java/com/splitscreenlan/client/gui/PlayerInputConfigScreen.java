package com.splitscreenlan.client.gui;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.input.SdlGamepadManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * Detailed per-player input configuration screen.
 * Allows each player to independently configure Keyboard & Mouse or any connected SDL controller,
 * plus deadzone, look sensitivity, and Y-axis inversion.
 */
public final class PlayerInputConfigScreen extends Screen {
    private final Screen parent;
    private final PlayerInputProfile profile;

    public PlayerInputConfigScreen(Screen parent, PlayerInputProfile profile) {
        super(Component.literal("Player " + (profile.getPlayerIndex() + 1) + " Input Settings"));
        this.parent = parent;
        this.profile = profile;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int y = 40;
        int buttonWidth = 240;
        int buttonHeight = 20;
        int spacing = 24;

        SdlGamepadManager gamepadManager = SplitscreenLanClient.getInputRouter().getSdlGamepadManager();
        gamepadManager.refreshDevices();

        // 1. Input Device Type
        addRenderableWidget(Button.builder(
                deviceTypeLabel(),
                btn -> {
                    InputDeviceType[] values = InputDeviceType.values();
                    InputDeviceType next = values[(profile.getDeviceType().ordinal() + 1) % values.length];
                    profile.setDeviceType(next);
                    rebuildWidgets();
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight).build());
        y += spacing;

        // 2. SDL Controller Slot (shown when GAMEPAD_SDL is selected)
        if (profile.getDeviceType() == InputDeviceType.GAMEPAD_SDL) {
            addRenderableWidget(Button.builder(
                    sdlDeviceLabel(gamepadManager),
                    btn -> {
                        int maxSlots = Math.max(4, gamepadManager.getConnectedGamepads().size());
                        int next = (profile.getSdlDeviceIndex() + 1) % maxSlots;
                        profile.setSdlDeviceIndex(next);
                        btn.setMessage(sdlDeviceLabel(gamepadManager));
                    }
            ).bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight).build());
            y += spacing;

            // Deadzone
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
            ).bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight).build());
            y += spacing;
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
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight).build());
        y += spacing;

        // 4. Invert Y
        addRenderableWidget(Button.builder(
                invertYLabel(),
                btn -> {
                    profile.setInvertY(!profile.isInvertY());
                    btn.setMessage(invertYLabel());
                }
        ).bounds(centerX - buttonWidth / 2, y, buttonWidth, buttonHeight).build());

        // Done
        addRenderableWidget(Button.builder(
                CommonComponents.GUI_DONE,
                btn -> onClose()
        ).bounds(centerX - 100, this.height - 28, 200, buttonHeight).build());
    }

    private Component deviceTypeLabel() {
        return Component.literal("Device: ")
                .append(Component.translatable(profile.getDeviceType().getTranslationKey()));
    }

    private Component sdlDeviceLabel(SdlGamepadManager manager) {
        int idx = profile.getSdlDeviceIndex();
        List<SdlGamepadManager.ConnectedGamepad> list = manager.getConnectedGamepads();
        if (idx >= 0 && idx < list.size()) {
            return Component.literal("Controller #" + (idx + 1) + ": " + list.get(idx).name());
        }
        return Component.literal("Controller Slot #" + (Math.max(0, idx) + 1) + " (Not Connected)");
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
