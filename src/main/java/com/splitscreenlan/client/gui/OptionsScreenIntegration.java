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
 * Places the button cleanly below Telemetry Data when space allows, or beside Done on small/minimized windows.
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

            // Locate Done button (bottom-most widget)
            AbstractWidget doneButton = null;
            for (AbstractWidget w : widgets) {
                if (doneButton == null || w.getY() > doneButton.getY()) {
                    doneButton = w;
                }
            }

            // Locate the bottom-most grid button above Done (Telemetry Data / Credits & Attribution)
            AbstractWidget lastGridButton = null;
            for (AbstractWidget w : widgets) {
                if (w == doneButton) {
                    continue;
                }
                if (lastGridButton == null || w.getY() > lastGridButton.getY()) {
                    lastGridButton = w;
                }
            }

            int buttonHeight = 20;
            int x;
            int y;
            int buttonWidth;

            if (lastGridButton != null && doneButton != null
                    && lastGridButton.getY() + lastGridButton.getHeight() + 26 <= doneButton.getY()) {
                // Plenty of vertical room (normal / maximized): place cleanly under Telemetry Data
                buttonWidth = 150;
                x = scaledWidth / 2 - 155;
                y = lastGridButton.getY() + lastGridButton.getHeight() + 6;
            } else if (doneButton != null && doneButton.getX() + doneButton.getWidth() + 94 <= scaledWidth - 4) {
                // Compact / minimized window: place cleanly to the right of Done
                buttonWidth = 88;
                x = doneButton.getX() + doneButton.getWidth() + 6;
                y = doneButton.getY();
            } else {
                // Ultra-narrow fallback: top-left beside Options title
                buttonWidth = 88;
                x = 8;
                y = 6;
            }

            Button splitscreenBtn = Button.builder(
                    Component.literal("Splitscreen..."),
                    btn -> client.gui.setScreen(new SplitscreenConfigScreen(screen))
            ).bounds(x, y, buttonWidth, buttonHeight).build();

            widgets.add(splitscreenBtn);
        });
    }
}
