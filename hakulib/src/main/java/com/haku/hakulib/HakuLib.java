package com.haku.hakulib;

import com.haku.hakulib.input.SdlGamepadManager;
import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Main entrypoint for HakuLib — shared client library for Haku's Fabric 26.3+ mods.
 */
public final class HakuLib implements ClientModInitializer {
    public static final String MOD_ID = "hakulib";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final SdlGamepadManager GAMEPAD_MANAGER = new SdlGamepadManager();

    @Override
    public void onInitializeClient() {
        GAMEPAD_MANAGER.initialize();
        LOGGER.info("HakuLib initialized.");
    }

    public static SdlGamepadManager getGamepadManager() {
        return GAMEPAD_MANAGER;
    }
}
