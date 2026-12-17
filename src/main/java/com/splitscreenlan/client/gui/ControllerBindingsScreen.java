package com.splitscreenlan.client.gui;

import com.haku.hakulib.input.SdlGamepadManager;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.input.GuiCursorController;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import com.splitscreenlan.compat.ClientGui;

/**
 * Per-player controller button remapping screen (accessible from Player Controls).
 * Click any action and press any button on the assigned controller to bind it.
 */
public final class ControllerBindingsScreen extends Screen {
    private record BindingEntry(String key, String label, int defaultButton) {
    }

    private static final BindingEntry[] ENTRIES = new BindingEntry[]{
            new BindingEntry("jump", "Jump", 0),
            new BindingEntry("sneak", "Sneak", 1),
            new BindingEntry("swap_offhand", "Swap Offhand", 2),
            new BindingEntry("inventory", "Inventory", 3),
            new BindingEntry("pause", "Pause Menu", 6),
            new BindingEntry("sprint", "Sprint", 7),
            new BindingEntry("hotbar_prev", "Hotbar Left", 9),
            new BindingEntry("hotbar_next", "Hotbar Right", 10),
            new BindingEntry("perspective", "Camera (F5)", 11),
            new BindingEntry("drop", "Drop Item", 12),
            new BindingEntry("cursor_click", "Cursor Click (GUI)", 0),
            new BindingEntry("cursor_right_click", "Cursor Right Click", 2),
            new BindingEntry("quick_move", "Quick Move Stacks", 7),
            new BindingEntry("scroll_up", "Scroll Up / Lists", 10),
            new BindingEntry("scroll_down", "Scroll Down / Lists", 9)
    };

    private boolean listeningArmed = false;

    private final Screen parent;
    private final PlayerInputProfile profile;
    private String listeningKey = null;

    public ControllerBindingsScreen(Screen parent, PlayerInputProfile profile) {
        super(Component.literal("Controller Controls — " + profile.getPlayerName()));
        this.parent = parent;
        this.profile = profile;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int colW = 150;
        int gap = 8;
        int leftX = centerX - colW - gap / 2;
        int rightX = centerX + gap / 2;
        int rowH = 20;
        int stepY = 22;
        int startY = 32;

        for (int i = 0; i < ENTRIES.length; i++) {
            BindingEntry entry = ENTRIES[i];
            int col = i % 2;
            int row = i / 2;
            int x = (col == 0) ? leftX : rightX;
            int y = startY + row * stepY;

            addRenderableWidget(Button.builder(
                    formatLabel(entry),
                    btn -> {
                        listeningKey = entry.key();
                        // Wait for the selecting button to be released before capturing the new one.
                        listeningArmed = false;
                        GuiCursorController.setSuppressed(true);
                        rebuildWidgets();
                    }
            ).bounds(x, y, colW, rowH).build());
        }

        int rows = (ENTRIES.length + 1) / 2;
        int bottomY = Math.min(this.height - 28, startY + rows * stepY + 4);
        addRenderableWidget(Button.builder(
                Component.literal("Reset Defaults"),
                btn -> {
                    profile.resetBindings();
                    listeningKey = null;
                    listeningArmed = false;
                    SplitscreenLanClient.getConfigManager().save();
                    rebuildWidgets();
                }
        ).bounds(leftX, bottomY, colW, rowH).build());

        addRenderableWidget(Button.builder(
                CommonComponents.GUI_DONE,
                btn -> onClose()
        ).bounds(rightX, bottomY, colW, rowH).build());
    }

    @Override
    public void tick() {
        super.tick();
        if (listeningKey == null) {
            GuiCursorController.setSuppressed(false);
            return;
        }
        GuiCursorController.setSuppressed(true);
        if (profile.getSdlDeviceIndex() < 0) {
            return;
        }
        SdlGamepadManager gm = SplitscreenLanClient.getInputRouter().getSdlGamepadManager();
        int pressed = gm.getFirstPressedButtonIndex(profile.getSdlDeviceIndex());
        if (!listeningArmed) {
            // Ignore the button that opened the listening state: wait until everything is released.
            if (pressed < 0) {
                listeningArmed = true;
            }
            return;
        }
        if (pressed >= 0) {
            profile.setBinding(listeningKey, pressed);
            listeningKey = null;
            listeningArmed = false;
            GuiCursorController.setSuppressed(false);
            SplitscreenLanClient.getConfigManager().save();
            rebuildWidgets();
        }
    }

    @Override
    public void removed() {
        GuiCursorController.setSuppressed(false);
        super.removed();
    }

    private Component formatLabel(BindingEntry entry) {
        if (entry.key().equals(listeningKey)) {
            return Component.literal("> Press Button... <");
        }
        int btn = profile.getBinding(entry.key(), entry.defaultButton());
        return Component.literal(entry.label() + ": " + buttonName(btn));
    }

    private static String buttonName(int idx) {
        return switch (idx) {
            case 0 -> "A / Cross";
            case 1 -> "B / Circle";
            case 2 -> "X / Square";
            case 3 -> "Y / Triangle";
            case 6 -> "Start / Opt";
            case 7 -> "L3";
            case 8 -> "R3";
            case 9 -> "L1 / LB";
            case 10 -> "R1 / RB";
            case 11 -> "D-Pad Up";
            case 12 -> "D-Pad Down";
            case 13 -> "D-Pad Left";
            case 14 -> "D-Pad Right";
            default -> "Btn " + idx;
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(this.font, this.title, this.width / 2, 14, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        listeningKey = null;
        SplitscreenLanClient.getConfigManager().save();
        if (this.minecraft != null) {
            ClientGui.setScreen(this.minecraft, this.parent);
        }
    }
}
