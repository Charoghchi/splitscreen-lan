package com.splitscreenlan;

import com.splitscreenlan.client.SplitscreenKeybinds;
import com.splitscreenlan.client.gui.OptionsScreenIntegration;
import com.splitscreenlan.client.render.SplitscreenOverlayRenderer;
import com.splitscreenlan.config.ConfigManager;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.input.GuiCursorController;
import com.splitscreenlan.input.InputRouter;
import com.splitscreenlan.session.SplitscreenSessionManager;
import com.splitscreenlan.viewport.ViewportManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Main client entrypoint for Splitscreen LAN.
 * Designed with strict isolation and zero-conflict architecture for large modpacks.
 */
public final class SplitscreenLanClient implements ClientModInitializer {
    public static final String MOD_ID = "splitscreen-lan";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static ConfigManager configManager;
    private static ViewportManager viewportManager;
    private static InputRouter inputRouter;
    private static SplitscreenSessionManager sessionManager;

    @Override
    public void onInitializeClient() {
        LOGGER.info("Initializing Splitscreen LAN (client, Fabric 26.x)...");
        LOGGER.info("Runtime: Splitscreen LAN {} / HakuLib {} / Minecraft {} / Fabric API {}",
                modVersion(MOD_ID),
                modVersion("hakulib"),
                modVersion("minecraft"),
                modVersion("fabric-api"));

        configManager = new ConfigManager();
        SplitscreenConfig config = configManager.load();
        // A new launch always starts clean: no tiled layout, no remembered guest players. Without
        // this the game reopened with split-screen "on" and only one window, which looked broken.
        config.resetForNewSession();
        configManager.save();

        viewportManager = new ViewportManager(config);
        inputRouter = new InputRouter(config);
        sessionManager = new SplitscreenSessionManager(config, viewportManager, inputRouter);
        LOGGER.info("Screen bridge: {}", com.splitscreenlan.compat.ClientGui.describe());
        SplitscreenKeybinds.register();
        SplitscreenOverlayRenderer.register();
        OptionsScreenIntegration.register();
        GuiCursorController.register();

        // Reset back to Singleplayer whenever leaving a world
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            config.setSplitscreenEnabled(true);
        });

        LOGGER.info(
                "Splitscreen LAN initialized (players={}, layout={}).",
                config.getPlayerCount(),
                config.getLayoutMode()
        );
    }

    private static String modVersion(String id) {
        try {
            return net.fabricmc.loader.api.FabricLoader.getInstance()
                    .getModContainer(id)
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse("absent");
        } catch (Throwable t) {
            return "unknown";
        }
    }

    public static ConfigManager getConfigManager() {
        return configManager;
    }

    public static SplitscreenConfig getConfig() {
        return configManager.getConfig();
    }

    public static ViewportManager getViewportManager() {
        return viewportManager;
    }

    public static InputRouter getInputRouter() {
        return inputRouter;
    }

    public static SplitscreenSessionManager getSessionManager() {
        return sessionManager;
    }
}
