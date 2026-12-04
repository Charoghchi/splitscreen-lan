package com.splitscreenlan;

import com.splitscreenlan.client.SplitscreenKeybinds;
import com.splitscreenlan.client.gui.OptionsScreenIntegration;
import com.splitscreenlan.client.render.SplitscreenOverlayRenderer;
import com.splitscreenlan.config.ConfigManager;
import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.input.InputRouter;
import com.splitscreenlan.session.SplitscreenSessionManager;
import com.splitscreenlan.viewport.ViewportManager;
import net.fabricmc.api.ClientModInitializer;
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
        LOGGER.info("Initializing Splitscreen LAN for Minecraft 26.3...");

        configManager = new ConfigManager();
        SplitscreenConfig config = configManager.load();

        viewportManager = new ViewportManager(config);
        inputRouter = new InputRouter(config);
        sessionManager = new SplitscreenSessionManager(config, viewportManager, inputRouter);
        SplitscreenKeybinds.register();
        SplitscreenOverlayRenderer.register();
        OptionsScreenIntegration.register();

        LOGGER.info(
                "Splitscreen LAN initialized (players={}, layout={}).",
                config.getPlayerCount(),
                config.getLayoutMode()
        );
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
