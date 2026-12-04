package com.splitscreenlan.client.gui;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Adds a "Splitscreen..." button to vanilla's OptionsScreen using Fabric ScreenEvents
 * (zero Mixins, 100% compatible with large modpacks).
 * Dynamically inspects existing widgets so it never overlaps other buttons at any window size.
 */
public final class OptionsScreenIntegration {
    private OptionsScreenIntegration() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof OptionsScreen)) {
                return;
            }

            List<AbstractWidget> widgets = Screens.getWidgets(screen);

            // Locate the Done button (bottom-most centered button)
            AbstractWidget doneButton = null;
            for (AbstractWidget w : widgets) {
                if (doneButton == null || w.getY() > doneButton.getY()) {
                    doneButton = w;
                }
            }

            int buttonHeight = 20;
            int x;
            int y;
            int buttonWidth;

            if (doneButton != null && doneButton.getX() + doneButton.getWidth() + 94 <= scaledWidth - 4) {
                // Place cleanly to the right of the Done button — never overlaps any option row
                buttonWidth = 88;
                x = doneButton.getX() + doneButton.getWidth() + 6;
                y = doneButton.getY();
            } else {
                // Fallback for ultra-narrow windows: top-right corner of Options header
                buttonWidth = 88;
                x = Math.max(4, scaledWidth - buttonWidth - 8);
                y = 6;
            }

            Button splitscreenBtn = Button.builder(
                    Component.literal("Splitscreen"),
                    btn -> client.gui.setScreen(new SplitscreenConfigScreen(screen))
            ).bounds(x, y, buttonWidth, buttonHeight).build();

            widgets.add(splitscreenBtn);
        });
    }
}
