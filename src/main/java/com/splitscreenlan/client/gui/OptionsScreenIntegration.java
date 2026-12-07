package com.splitscreenlan.client.gui;

import com.splitscreenlan.SplitscreenLanClient;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import java.util.List;
import com.splitscreenlan.compat.ClientGui;

/**
 * Integrates Splitscreen buttons into PauseScreen ("Splitscreen...") and TitleScreen ("Join Splitscreen LAN")
 * using Fabric ScreenEvents (zero Mixins, 100% compatible with large modpacks).
 */
public final class OptionsScreenIntegration {
    private static boolean autoJoinAttempted = false;

    private OptionsScreenIntegration() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof PauseScreen) {
                addPauseScreenButton(client, screen, scaledWidth, scaledHeight);
            } else if (screen instanceof TitleScreen) {
                addTitleScreenJoinButton(client, screen, scaledWidth);
            }
        });
    }

    private static void addPauseScreenButton(
            net.minecraft.client.Minecraft client,
            net.minecraft.client.gui.screens.Screen screen,
            int scaledWidth,
            int scaledHeight
    ) {
        List<AbstractWidget> widgets = Screens.getWidgets(screen);

        AbstractWidget bottomButton = null;
        for (AbstractWidget w : widgets) {
            if (bottomButton == null || w.getY() > bottomButton.getY()) {
                bottomButton = w;
            }
        }

        int buttonWidth = 204;
        int buttonHeight = 20;
        int x = scaledWidth / 2 - buttonWidth / 2;
        int y = (bottomButton != null)
                ? bottomButton.getY() + bottomButton.getHeight() + 6
                : scaledHeight / 4 + 120;

        if (y + buttonHeight > scaledHeight - 6) {
            buttonWidth = 98;
            x = scaledWidth - buttonWidth - 8;
            y = scaledHeight - buttonHeight - 8;
        }

        Button splitscreenBtn = Button.builder(
                Component.literal("Splitscreen..."),
                btn -> ClientGui.setScreen(client, new SplitscreenConfigScreen(screen))
        ).bounds(x, y, buttonWidth, buttonHeight).build();

        widgets.add(splitscreenBtn);
    }

    private static void addTitleScreenJoinButton(
            net.minecraft.client.Minecraft client,
            net.minecraft.client.gui.screens.Screen screen,
            int scaledWidth
    ) {
        // Auto-join LAN world when launched as a secondary Splitscreen instance (-Dsplitscreen.autojoin=host:port)
        if (!autoJoinAttempted) {
            String autoJoin = System.getProperty("splitscreen.autojoin", "");
            if (!autoJoin.isBlank() && autoJoin.contains(":")) {
                autoJoinAttempted = true;
                try {
                    String[] parts = autoJoin.split(":");
                    String host = parts[0];
                    int port = Integer.parseInt(parts[1]);
                    ServerAddress address = new ServerAddress(host, port);
                    ServerData data = new ServerData("Splitscreen LAN", autoJoin, ServerData.Type.LAN);
                    ConnectScreen.startConnecting(screen, client, address, data, false, null);
                    return;
                } catch (Throwable ignored) {
                }
            }
        }

        var udp = SplitscreenLanClient.getSessionManager().getUdpCoordinator();
        int lanPort = udp.getDiscoveredLanPort();
        int slot = udp.getAssignedSlot();

        if (slot == 0 && lanPort <= 0) {
            return;
        }

        int buttonWidth = 148;
        int buttonHeight = 20;
        int x = scaledWidth - buttonWidth - 8;
        int y = 8;

        Component label = (lanPort > 0)
                ? Component.literal("Join Splitscreen (:" + lanPort + ")")
                : Component.literal("Splitscreen P" + (slot + 1) + " Ready");

        Button joinBtn = Button.builder(label, btn -> {
            int port = udp.getDiscoveredLanPort();
            if (port > 0) {
                String hostPort = "127.0.0.1:" + port;
                ServerAddress address = new ServerAddress("127.0.0.1", port);
                ServerData data = new ServerData("Splitscreen LAN", hostPort, ServerData.Type.LAN);
                ConnectScreen.startConnecting(screen, client, address, data, false, null);
            } else {
                ClientGui.setScreen(client, new SplitscreenConfigScreen(screen));
            }
        }).bounds(x, y, buttonWidth, buttonHeight).build();

        Screens.getWidgets(screen).add(joinBtn);
    }
}
