package com.splitscreenlan.client.gui;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;
import com.splitscreenlan.compat.ClientGui;

/**
 * Dedicated auto-join screen shown on secondary split-screen windows (P2..P4)
 * instead of the normal TitleScreen. Automatically connects straight into Player 1's LAN world.
 */
public final class SplitscreenAutoJoinScreen extends Screen {
    private final String hostAddress;
    private final String playerName;
    private int ticksWaited = 0;
    private boolean connectTriggered = false;
    private String statusText;

    public SplitscreenAutoJoinScreen(String hostAddress, String playerName) {
        super(Component.literal("Splitscreen — Joining World"));
        this.hostAddress = hostAddress;
        this.playerName = playerName;
        this.statusText = "Connecting " + playerName + " to " + hostAddress + "...";
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int centerY = this.height / 2;

        addRenderableWidget(Button.builder(
                Component.literal("Join Now"),
                btn -> triggerConnect()
        ).bounds(centerX - 102, centerY + 24, 98, 20).build());

        addRenderableWidget(Button.builder(
                CommonComponents.GUI_CANCEL,
                btn -> {
                    if (this.minecraft != null) {
                        ClientGui.setScreen(this.minecraft, new TitleScreen());
                    }
                }
        ).bounds(centerX + 4, centerY + 24, 98, 20).build());
    }

    @Override
    public void tick() {
        super.tick();
        if (!connectTriggered && ++ticksWaited >= 15) {
            triggerConnect();
        }
    }

    private void triggerConnect() {
        if (this.minecraft == null || this.hostAddress == null || this.hostAddress.isBlank()) {
            return;
        }
        connectTriggered = true;
        this.statusText = "Joining " + this.hostAddress + "...";

        try {
            ServerAddress address = ServerAddress.parseString(this.hostAddress);
            ServerData serverData = new ServerData("Splitscreen LAN", this.hostAddress, ServerData.Type.LAN);

            for (Method m : ConnectScreen.class.getMethods()) {
                if ("startConnecting".equals(m.getName())) {
                    int count = m.getParameterCount();
                    if (count == 6) {
                        m.invoke(null, this, this.minecraft, address, serverData, false, null);
                        return;
                    } else if (count == 5) {
                        m.invoke(null, this, this.minecraft, address, serverData, false);
                        return;
                    }
                }
            }
            this.statusText = "Could not invoke ConnectScreen automatically. Click Join Now or use Multiplayer.";
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.error("Auto-join failed: {}", t.getMessage(), t);
            this.statusText = "Connection failed: " + t.getMessage();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        graphics.centeredText(this.font, this.title, centerX, centerY - 36, 0xFFFFFFFF);
        graphics.centeredText(this.font, Component.literal(this.statusText), centerX, centerY - 12, 0xFFCCCCCC);
        graphics.centeredText(
                this.font,
                Component.literal("Player: " + this.playerName),
                centerX,
                centerY + 4,
                0xFF99DDFF
        );
    }
}
