package com.splitscreenlan.client;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.client.gui.SplitscreenConfigScreen;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.viewport.LayoutMode;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Registers client keybindings for toggling splitscreen, cycling layouts, and opening settings.
 */
public final class SplitscreenKeybinds {
    private static KeyMapping toggleSplitscreenKey;
    private static KeyMapping cycleLayoutKey;
    private static KeyMapping openConfigKey;

    private SplitscreenKeybinds() {
    }

    public static void register() {
        toggleSplitscreenKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.splitscreen-lan.toggle",
                InputConstants.KEY_F8,
                "category.splitscreen-lan.general"
        ));

        cycleLayoutKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.splitscreen-lan.cycle_layout",
                InputConstants.KEY_F9,
                "category.splitscreen-lan.general"
        ));

        openConfigKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.splitscreen-lan.open_config",
                InputConstants.KEY_F10,
                "category.splitscreen-lan.general"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(SplitscreenKeybinds::onClientTick);
    }

    private static void onClientTick(Minecraft client) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();

        while (toggleSplitscreenKey.consumeClick()) {
            boolean next = !config.isSplitscreenEnabled();
            config.setSplitscreenEnabled(next);
            SplitscreenLanClient.getConfigManager().save();
            if (client.player != null) {
                client.player.displayClientMessage(
                        Component.literal("Splitscreen: " + (next ? "ON" : "OFF")),
                        true
                );
            }
        }

        while (cycleLayoutKey.consumeClick()) {
            LayoutMode nextLayout = config.getLayoutMode().next();
            config.setLayoutMode(nextLayout);
            SplitscreenLanClient.getConfigManager().save();
            if (client.player != null) {
                client.player.displayClientMessage(
                        Component.translatable("option.splitscreen-lan.layout",
                                Component.translatable(nextLayout.getTranslationKey())),
                        true
                );
            }
        }

        while (openConfigKey.consumeClick()) {
            client.setScreen(new SplitscreenConfigScreen(client.screen));
        }

        SplitscreenLanClient.getInputRouter().pollAll();
    }
}
