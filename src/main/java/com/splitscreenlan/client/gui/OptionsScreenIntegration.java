package com.splitscreenlan.client.gui;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Adds a "Splitscreen..." button to the in-game PauseScreen using Fabric ScreenEvents
 * (zero Mixins, 100% compatible with large modpacks).
 */
public final class OptionsScreenIntegration {
    private OptionsScreenIntegration() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof PauseScreen)) {
                return;
            }

            List<AbstractWidget> widgets = Screens.getWidgets(screen);

            // Find the bottom-most button in PauseScreen (e.g., "Save and Quit to Title" / "Disconnect")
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

            // Keep inside the window even on very small/minimized screens
            if (y + buttonHeight > scaledHeight - 6) {
                buttonWidth = 98;
                x = scaledWidth - buttonWidth - 8;
                y = scaledHeight - buttonHeight - 8;
            }

            Button splitscreenBtn = Button.builder(
                    Component.literal("Splitscreen..."),
                    btn -> client.gui.setScreen(new SplitscreenConfigScreen(screen))
            ).bounds(x, y, buttonWidth, buttonHeight).build();

            widgets.add(splitscreenBtn);
        });
    }
}
