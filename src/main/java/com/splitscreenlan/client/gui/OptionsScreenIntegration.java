package com.splitscreenlan.client.gui;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

/**
 * Adds a "Splitscreen..." button to vanilla's OptionsScreen using Fabric ScreenEvents
 * (zero Mixins, 100% compatible with large modpacks).
 */
public final class OptionsScreenIntegration {
    private OptionsScreenIntegration() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof OptionsScreen) {
                int buttonWidth = 150;
                int buttonHeight = 20;
                int x = scaledWidth / 2 - buttonWidth / 2;
                // Positioned cleanly below Credits/Telemetry Data and above the Done button
                int y = scaledHeight - 54;

                Button splitscreenBtn = Button.builder(
                        Component.literal("Splitscreen..."),
                        btn -> client.gui.setScreen(new SplitscreenConfigScreen(screen))
                ).bounds(x, y, buttonWidth, buttonHeight).build();

                Screens.getButtons(screen).add(splitscreenBtn);
            }
        });
    }
}
