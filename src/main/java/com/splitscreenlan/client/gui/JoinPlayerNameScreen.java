package com.splitscreenlan.client.gui;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.session.SplitscreenInstanceLauncher;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import com.splitscreenlan.compat.ClientGui;

/**
 * Compact name-entry modal shown when a new player (P2..P4) joins via controller prompt.
 * Lets the player choose their exact username before launching and joining the LAN world.
 */
public final class JoinPlayerNameScreen extends Screen {
    private final Screen parent;
    private final int targetSlot;
    private final int sdlDeviceIndex;
    private final String deviceName;
    private EditBox nameBox;

    public JoinPlayerNameScreen(Screen parent, int targetSlot, int sdlDeviceIndex, String deviceName) {
        super(Component.literal("Join as Player " + (targetSlot + 1)));
        this.parent = parent;
        this.targetSlot = targetSlot;
        this.sdlDeviceIndex = sdlDeviceIndex;
        this.deviceName = deviceName;
    }

    @Override
    protected void init() {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        PlayerInputProfile profile = config.getProfile(targetSlot);

        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int boxW = 200;

        String initialName = (profile.getPlayerName() != null && !profile.getPlayerName().isBlank())
                ? profile.getPlayerName()
                : ("Player" + (targetSlot + 1));

        this.nameBox = new EditBox(
                this.font,
                centerX - boxW / 2,
                centerY - 12,
                boxW,
                20,
                Component.literal("Player Name")
        );
        this.nameBox.setMaxLength(16);
        this.nameBox.setValue(initialName);
        addRenderableWidget(this.nameBox);
        setInitialFocus(this.nameBox);

        int btnW = 96;
        addRenderableWidget(Button.builder(
                Component.literal("Join Game"),
                btn -> confirmAndLaunch()
        ).bounds(centerX - boxW / 2, centerY + 18, btnW, 20).build());

        addRenderableWidget(Button.builder(
                CommonComponents.GUI_CANCEL,
                btn -> onClose()
        ).bounds(centerX + boxW / 2 - btnW, centerY + 18, btnW, 20).build());
    }

    private void confirmAndLaunch() {
        String chosenName = this.nameBox != null ? this.nameBox.getValue().trim() : "";
        if (chosenName.isEmpty()) {
            chosenName = "Player" + (targetSlot + 1);
        }

        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (!config.isSplitscreenEnabled()) {
            config.setSplitscreenEnabled(true);
            config.setPlayerCount(Math.max(2, targetSlot + 1));
        } else if (config.getPlayerCount() <= targetSlot) {
            config.setPlayerCount(Math.min(SplitscreenConfig.MAX_PLAYERS, targetSlot + 1));
        }

        PlayerInputProfile profile = config.getProfile(targetSlot);
        profile.setPlayerName(chosenName);
        profile.setDeviceType(InputDeviceType.GAMEPAD_SDL);
        profile.setSdlDeviceIndex(sdlDeviceIndex);
        SplitscreenLanClient.getConfigManager().save();

        // Auto-publish LAN, show "Please wait" banner, and launch lightweight real player session
        com.splitscreenlan.client.ControllerJoinPromptManager.showLaunchingBanner(chosenName);
        int lanPort = SplitscreenLanClient.getSessionManager().getLanBridge().ensureLanPublished(this.minecraft);
        SplitscreenInstanceLauncher.launchPlayerInstance(targetSlot, profile, lanPort);

        if (this.minecraft != null) {
            if (this.minecraft.player != null) {
                this.minecraft.player.sendOverlayMessage(
                        Component.translatable("prompt.splitscreen-lan.joined", chosenName, deviceName)
                );
            }
            ClientGui.setScreen(this.minecraft, this.parent);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        graphics.centeredText(this.font, this.title, centerX, centerY - 40, 0xFFFFFFFF);
        graphics.centeredText(this.font, Component.literal(deviceName), centerX, centerY - 26, 0xFFAAAAAA);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            ClientGui.setScreen(this.minecraft, this.parent);
        }
    }
}
