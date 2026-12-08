package com.haku.hakulib;

import com.haku.hakulib.input.SdlGamepadManager;
import com.haku.hakulib.window.SdlCursorController;
import com.haku.hakulib.window.SdlWindowLayoutManager;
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
    private static final SdlWindowLayoutManager WINDOW_LAYOUT_MANAGER = new SdlWindowLayoutManager();
    private static final SdlCursorController CURSOR_CONTROLLER = new SdlCursorController();

    @Override
    public void onInitializeClient() {
        GAMEPAD_MANAGER.initialize();
        WINDOW_LAYOUT_MANAGER.initialize();
        CURSOR_CONTROLLER.initialize();
        LOGGER.info("HakuLib initialized.");
    }

    public static SdlGamepadManager getGamepadManager() {
        return GAMEPAD_MANAGER;
    }

    public static SdlWindowLayoutManager getWindowLayoutManager() {
        return WINDOW_LAYOUT_MANAGER;
    }

    public static SdlCursorController getCursorController() {
        return CURSOR_CONTROLLER;
    }
}
