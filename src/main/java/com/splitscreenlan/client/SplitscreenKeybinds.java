package com.splitscreenlan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.client.gui.SplitscreenAutoJoinScreen;
import com.splitscreenlan.client.gui.SplitscreenConfigScreen;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.input.GamepadInputApplier;
import com.splitscreenlan.viewport.LayoutMode;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import com.splitscreenlan.compat.ClientGui;

/**
 * Registers client keybindings for toggling splitscreen, cycling layouts, and opening settings.
 * Targets the Minecraft 26.x API (KeyMappingHelper, KeyMapping.Category, Minecraft.gui.setScreen),
 * verified on 26.1.x, 26.2 and 26.3.
 */
public final class SplitscreenKeybinds {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(SplitscreenLanClient.MOD_ID, "general")
    );

    private static KeyMapping toggleSplitscreenKey;
    private static KeyMapping cycleLayoutKey;
    private static KeyMapping openConfigKey;
    private static int tickCounter = 0;
    private static int lastPeerCount = 0;
    private static boolean autoJoinHandled = false;

    private SplitscreenKeybinds() {
    }

    public static void register() {
        toggleSplitscreenKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.splitscreen-lan.toggle",
                InputConstants.KEY_F8,
                CATEGORY
        ));

        cycleLayoutKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.splitscreen-lan.cycle_layout",
                InputConstants.KEY_F9,
                CATEGORY
        ));

        openConfigKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.splitscreen-lan.open_config",
                InputConstants.KEY_F10,
                CATEGORY
        ));

        ClientTickEvents.END_CLIENT_TICK.register(SplitscreenKeybinds::onClientTick);
        // Guest windows borrow the player's music setting in memory; give it back on shutdown.
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING
                .register(MusicGate::restore);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING
                .register(GuestPerformance::restore);
    }

    private static void onClientTick(Minecraft client) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();

        // Dedicated Auto-Join Screen for secondary guest windows (P2..P4)
        if (!autoJoinHandled && config.isAutoJoinGuestWindow() && ClientGui.screen(client) instanceof TitleScreen) {
            String autoJoinTarget = System.getProperty("splitscreen.autojoin", "");
            if (!autoJoinTarget.isBlank()) {
                autoJoinHandled = true;
                String user = client.getUser() != null ? client.getUser().getName() : "Player2";
                ClientGui.setScreen(client, new SplitscreenAutoJoinScreen(autoJoinTarget, user));
                return;
            }
        }

        while (toggleSplitscreenKey.consumeClick()) {
            boolean next = !config.isSplitscreenEnabled();
            config.setSplitscreenEnabled(next);
            SplitscreenLanClient.getConfigManager().save();
            SplitscreenWindowController.syncWindowLayout(client);
            if (client.player != null) {
                client.player.sendOverlayMessage(
                        Component.literal("Splitscreen: " + (next ? "ON" : "OFF"))
                );
            }
        }

        while (cycleLayoutKey.consumeClick()) {
            LayoutMode nextLayout = config.getLayoutMode().next();
            config.setLayoutMode(nextLayout);
            SplitscreenLanClient.getConfigManager().save();
            SplitscreenWindowController.syncWindowLayout(client);
            if (client.player != null) {
                client.player.sendOverlayMessage(
                        Component.translatable("option.splitscreen-lan.layout",
                                Component.translatable(nextLayout.getTranslationKey()))
                );
            }
        }

        while (openConfigKey.consumeClick()) {
            ClientGui.setScreen(client, new SplitscreenConfigScreen(ClientGui.screen(client)));
        }

        SplitscreenLanClient.getInputRouter().pollAll();
        GamepadInputApplier.applyToActiveSlot(client, SplitscreenLanClient.getInputRouter());
        ControllerJoinPromptManager.tick(client);
        SplitscreenLanClient.getSessionManager().getLanBridge().tick(client);

        var udp = SplitscreenLanClient.getSessionManager().getUdpCoordinator();
        if (++tickCounter >= 10) {
            tickCounter = 0;
            int lanPort = SplitscreenLanClient.getSessionManager().getLanBridge().getLanPort();
            udp.broadcastHeartbeat(config, lanPort);
            int currentPeers = udp.getActivePeerCount();
            if (currentPeers > 0 && client.options != null && client.options.pauseOnLostFocus) {
                // Critical for simultaneous multi-window splitscreen control (like Modrinth Splitscreen Support)
                client.options.pauseOnLostFocus = false;
            }
            if (currentPeers != lastPeerCount) {
                if (currentPeers > lastPeerCount) {
                    ControllerJoinPromptManager.clearLaunchingBanner();
                }
                lastPeerCount = currentPeers;
                SplitscreenWindowController.syncWindowLayout(client);
            }
        }
        if (udp.consumeRemoteLayoutDirty()) {
            SplitscreenWindowController.syncWindowLayout(client);
        }

        // Re-tiles this instance whenever a peer window opens or closes.
        SplitscreenWindowController.tick(client);
        // One soundtrack per screen: only the host window plays music.
        MusicGate.tick(client);
        // Guests render cheaper so two clients stay playable on one machine.
        GuestPerformance.tick(client);
        // Rolls back a guest slot whose window never managed to connect.
        com.splitscreenlan.session.GuestLaunchWatchdog.tick(client);
    }
}
