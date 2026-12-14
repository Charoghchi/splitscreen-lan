package com.splitscreenlan.client.gui;

import com.haku.hakulib.input.SdlGamepadManager;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.client.SplitscreenWindowController;
import com.splitscreenlan.client.render.PlayerColors;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.viewport.LayoutMode;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import com.splitscreenlan.compat.ClientGui;

/**
 * Compact, vanilla-style configuration screen for Splitscreen LAN.
 * Only lists actually detected input devices (Keyboard & Mouse + connected SDL controllers).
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
        SdlGamepadManager gamepadManager = SplitscreenLanClient.getInputRouter().getSdlGamepadManager();
        gamepadManager.refreshDevices();

        int centerX = this.width / 2;
        int colW = 150;
        int gap = 8;
        int leftX = centerX - colW - gap / 2;
        int rightX = centerX + gap / 2;
        int rowH = 20;
        int stepY = 24;
        int y = 34;

        // Row 1: Splitscreen ON/OFF | Players 2..4
        addRenderableWidget(Button.builder(
                Component.literal("Splitscreen: " + (config.isSplitscreenEnabled() ? "ON" : "OFF")),
                btn -> {
                    config.setSplitscreenEnabled(!config.isSplitscreenEnabled());
                    btn.setMessage(Component.literal("Splitscreen: " + (config.isSplitscreenEnabled() ? "ON" : "OFF")));
                }
        ).bounds(leftX, y, colW, rowH).build());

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
        ).bounds(rightX, y, colW, rowH).build());
        y += stepY;

        // Row 2: Layout | Aspect Ratio Fix
        addRenderableWidget(Button.builder(
                layoutLabel(config.getLayoutMode()),
                btn -> {
                    LayoutMode next = config.getLayoutMode().next();
                    config.setLayoutMode(next);
                    btn.setMessage(layoutLabel(next));
                }
        ).bounds(leftX, y, colW, rowH).build());

        addRenderableWidget(Button.builder(
                Component.literal("Guest RAM: " + config.getChildMaxRamMb() + " MB"),
                btn -> {
                    int[] steps = {512, 768, 1024, 1536, 2048};
                    int cur = config.getChildMaxRamMb();
                    int next = steps[0];
                    for (int s : steps) {
                        if (s > cur) {
                            next = s;
                            break;
                        }
                    }
                    config.setChildMaxRamMb(next);
                    btn.setMessage(Component.literal("Guest RAM: " + next + " MB"));
                }
        ).bounds(rightX, y, colW, rowH).build());
        y += stepY;

        // Row 3: Window Gap | Auto-Join Screen
        addRenderableWidget(Button.builder(
                Component.literal("Window Gap: " + config.getWindowGapPx() + "px"),
                btn -> {
                    int[] gaps = {0, 2, 4, 8};
                    int cur = config.getWindowGapPx();
                    int next = gaps[0];
                    for (int g : gaps) {
                        if (g > cur) {
                            next = g;
                            break;
                        }
                    }
                    config.setWindowGapPx(next);
                    btn.setMessage(Component.literal("Window Gap: " + next + "px"));
                }
        ).bounds(leftX, y, colW, rowH).build());

        addRenderableWidget(Button.builder(
                Component.literal("Auto-Join: " + (config.isAutoJoinGuestWindow() ? "ON" : "OFF")),
                btn -> {
                    config.setAutoJoinGuestWindow(!config.isAutoJoinGuestWindow());
                    btn.setMessage(Component.literal("Auto-Join: " + (config.isAutoJoinGuestWindow() ? "ON" : "OFF")));
                }
        ).bounds(rightX, y, colW, rowH).build());
        y += stepY;

        // Row 4: Auto-LAN | Player Labels
        addRenderableWidget(Button.builder(
                Component.literal("Auto-LAN: " + (config.isAutoLan() ? "ON" : "OFF")),
                btn -> {
                    config.setAutoLan(!config.isAutoLan());
                    btn.setMessage(Component.literal("Auto-LAN: " + (config.isAutoLan() ? "ON" : "OFF")));
                }
        ).bounds(leftX, y, colW, rowH).build());

        addRenderableWidget(Button.builder(
                Component.literal("Player Labels: " + (config.isShowPlayerLabels() ? "ON" : "OFF")),
                btn -> {
                    config.setShowPlayerLabels(!config.isShowPlayerLabels());
                    btn.setMessage(Component.literal("Player Labels: " + (config.isShowPlayerLabels() ? "ON" : "OFF")));
                }
        ).bounds(rightX, y, colW, rowH).build());
        y += stepY;

        // Row 5: Refresh Detected Devices (full width)
        addRenderableWidget(Button.builder(
                Component.literal("Refresh Devices (" + gamepadManager.getConnectedGamepads().size() + ")"),
                btn -> {
                    gamepadManager.refreshDevices();
                    rebuildWidgets();
                }
        ).bounds(leftX, y, colW * 2 + gap, rowH).build());
        y += stepY + 8;

        // Compact Per-Player Input rows (only real detected devices) + Edit + Remove (for P2..P4)
        int fullW = colW * 2 + gap;
        int editW = 46;
        int removeW = 22;
        int playerCount = config.getPlayerCount();

        for (int i = 0; i < playerCount; i++) {
            final int playerIdx = i;
            PlayerInputProfile profile = config.getProfile(playerIdx);
            boolean canRemove = (playerIdx > 0);
            int deviceBtnW = canRemove ? (fullW - editW - removeW - 8) : (fullW - editW - 4);

            addRenderableWidget(Button.builder(
                    playerDeviceLabel(playerIdx, profile, gamepadManager),
                    btn -> {
                        cycleDetectedDevice(profile, gamepadManager);
                        btn.setMessage(playerDeviceLabel(playerIdx, profile, gamepadManager));
                    }
            ).bounds(leftX, y, deviceBtnW, rowH).build());

            addRenderableWidget(Button.builder(
                    Component.literal("Edit"),
                    btn -> {
                        if (this.minecraft != null) {
                            ClientGui.setScreen(this.minecraft, new PlayerInputConfigScreen(this, profile));
                        }
                    }
            ).bounds(leftX + deviceBtnW + 4, y, editW, rowH).build());

            if (canRemove) {
                addRenderableWidget(Button.builder(
                        Component.literal("X"),
                        btn -> {
                            removePlayerSlot(playerIdx);
                            rebuildWidgets();
                        }
                ).bounds(leftX + deviceBtnW + editW + 8, y, removeW, rowH).build());
            }
            y += stepY;
        }

        // Done
        addRenderableWidget(Button.builder(
                CommonComponents.GUI_DONE,
                btn -> onClose()
        ).bounds(centerX - 100, this.height - 28, 200, rowH).build());
    }

    private void removePlayerSlot(int playerIdx) {
        PlayerInputProfile removed = config.getProfile(playerIdx);
        removed.setDeviceType(InputDeviceType.UNASSIGNED);
        removed.setSdlDeviceIndex(-1);
        if (config.getPlayerCount() > SplitscreenConfig.MIN_PLAYERS) {
            config.setPlayerCount(config.getPlayerCount() - 1);
        } else {
            config.setSplitscreenEnabled(false);
        }
        SplitscreenLanClient.getConfigManager().save();
    }

    public static List<DetectedOption> buildDetectedOptions(SdlGamepadManager manager) {
        List<DetectedOption> options = new ArrayList<>();
        options.add(new DetectedOption(InputDeviceType.KEYBOARD_MOUSE, -1, "Keyboard & Mouse"));
        for (SdlGamepadManager.ConnectedGamepad pad : manager.getConnectedGamepads()) {
            options.add(new DetectedOption(InputDeviceType.GAMEPAD_SDL, pad.index(), pad.name()));
        }
        options.add(new DetectedOption(InputDeviceType.UNASSIGNED, -1, "Off"));
        return options;
    }

    public static void cycleDetectedDevice(PlayerInputProfile profile, SdlGamepadManager manager) {
        List<DetectedOption> options = buildDetectedOptions(manager);
        int currentIdx = 0;
        for (int i = 0; i < options.size(); i++) {
            DetectedOption opt = options.get(i);
            if (opt.type() == profile.getDeviceType()
                    && (opt.type() != InputDeviceType.GAMEPAD_SDL || opt.sdlIndex() == profile.getSdlDeviceIndex())) {
                currentIdx = i;
                break;
            }
        }
        DetectedOption next = options.get((currentIdx + 1) % options.size());
        profile.setDeviceType(next.type());
        profile.setSdlDeviceIndex(next.sdlIndex());
    }

    public static Component playerDeviceLabel(int playerIndex, PlayerInputProfile profile, SdlGamepadManager manager) {
        String deviceName = resolveActiveDeviceName(profile, manager);
        // The slot number carries that player's colour, so it matches their window in game.
        Component slot = Component.literal("P" + (playerIndex + 1))
                .withStyle(style -> style.withColor(PlayerColors.accent(playerIndex)));
        return slot.append(Component.literal(": " + deviceName));
    }

    public static String resolveActiveDeviceName(PlayerInputProfile profile, SdlGamepadManager manager) {
        if (profile.getDeviceType() == InputDeviceType.KEYBOARD_MOUSE) {
            return "Keyboard & Mouse";
        }
        if (profile.getDeviceType() == InputDeviceType.GAMEPAD_SDL) {
            int idx = profile.getSdlDeviceIndex();
            List<SdlGamepadManager.ConnectedGamepad> pads = manager.getConnectedGamepads();
            if (idx >= 0 && idx < pads.size()) {
                return pads.get(idx).name();
            }
            // If previously assigned controller is disconnected, show as Off/Unassigned cleanly
            return "Off";
        }
        return "Off";
    }

    private static Component layoutLabel(LayoutMode mode) {
        return Component.translatable(
                "option.splitscreen-lan.layout",
                Component.translatable(mode.getTranslationKey())
        );
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(this.font, this.title, this.width / 2, 14, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        SplitscreenLanClient.getConfigManager().save();
        SplitscreenWindowController.syncWindowLayout(this.minecraft);
        if (this.minecraft != null) {
            ClientGui.setScreen(this.minecraft, this.parent);
        }
    }

    public record DetectedOption(InputDeviceType type, int sdlIndex, String label) {
    }
}
