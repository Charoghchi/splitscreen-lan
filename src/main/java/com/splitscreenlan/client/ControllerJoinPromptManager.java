package com.splitscreenlan.client;

import com.haku.hakulib.HakuLib;
import com.haku.hakulib.input.SdlGamepadManager;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.client.gui.JoinPlayerNameScreen;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;
import com.splitscreenlan.compat.ClientGui;

/**
 * Console-style controller join prompt:
 * When any unassigned controller presses a button in-game, shows a sleek HUD prompt:
 * "Join with <Controller Name>?  [X / A] Yes   [O / B] No"
 */
public final class ControllerJoinPromptManager {
    private static int pendingDeviceIndex = -1;
    private static String pendingDeviceName = "";
    private static int promptAgeTicks = 0;
    private static int dismissCooldownTicks = 0;
    private static int refreshTickCounter = 0;
    private static String launchingPlayerName = null;
    private static int launchingBannerTicks = 0;

    private ControllerJoinPromptManager() {
    }

    public static void showLaunchingBanner(String playerName) {
        launchingPlayerName = (playerName != null && !playerName.isBlank()) ? playerName : "Player";
        launchingBannerTicks = 20 * 25; // Auto-clear after 25s max, or immediately when peer connects
    }

    public static void clearLaunchingBanner() {
        launchingPlayerName = null;
        launchingBannerTicks = 0;
    }

    public static boolean hasLaunchingBanner() {
        return launchingPlayerName != null && launchingBannerTicks > 0;
    }

    public static String getLaunchingPlayerName() {
        return launchingPlayerName != null ? launchingPlayerName : "";
    }

    public static boolean hasActivePrompt() {
        return pendingDeviceIndex >= 0;
    }

    public static String getPendingDeviceName() {
        return pendingDeviceName;
    }

    public static void tick(Minecraft client) {
        if (launchingBannerTicks > 0) {
            launchingBannerTicks--;
            if (launchingBannerTicks == 0) {
                launchingPlayerName = null;
            }
        }
        if (client.level == null || client.player == null) {
            clearPrompt();
            clearLaunchingBanner();
            return;
        }

        SdlGamepadManager manager = HakuLib.getGamepadManager();
        if (++refreshTickCounter >= 40) {
            refreshTickCounter = 0;
            manager.refreshDevices();
        }

        if (dismissCooldownTicks > 0) {
            dismissCooldownTicks--;
        }

        // If a prompt is currently open, listen for X/A (Confirm) or O/B (Cancel)
        if (pendingDeviceIndex >= 0) {
            promptAgeTicks++;
            // Wait 8 ticks (~0.4s) after opening so the initial button press doesn't instantly confirm/cancel
            if (promptAgeTicks < 8) {
                return;
            }
            if (manager.isSouthPressed(pendingDeviceIndex)) {
                confirmJoin(client, pendingDeviceIndex, pendingDeviceName);
                clearPrompt();
                dismissCooldownTicks = 30;
                return;
            }
            if (manager.isEastPressed(pendingDeviceIndex) || promptAgeTicks > 300) {
                clearPrompt();
                dismissCooldownTicks = 30;
                return;
            }
            return;
        }

        if (dismissCooldownTicks > 0) {
            return;
        }

        // Scan for any unassigned controller pressing a button
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        List<SdlGamepadManager.ConnectedGamepad> pads = manager.getConnectedGamepads();
        for (SdlGamepadManager.ConnectedGamepad pad : pads) {
            if (!isDeviceAssigned(config, pad.index()) && manager.isAnyButtonPressed(pad.index())) {
                pendingDeviceIndex = pad.index();
                pendingDeviceName = pad.name();
                promptAgeTicks = 0;
                break;
            }
        }
    }

    private static boolean isDeviceAssigned(SplitscreenConfig config, int sdlIndex) {
        int activeSlots = config.isSplitscreenEnabled() ? config.getPlayerCount() : 1;
        for (int i = 0; i < activeSlots; i++) {
            PlayerInputProfile profile = config.getProfile(i);
            if (profile.getDeviceType() == InputDeviceType.GAMEPAD_SDL
                    && profile.getSdlDeviceIndex() == sdlIndex) {
                return true;
            }
        }
        return false;
    }

    private static void confirmJoin(Minecraft client, int sdlIndex, String deviceName) {
        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        int targetSlot;
        if (!config.isSplitscreenEnabled()) {
            targetSlot = 1;
        } else if (config.getPlayerCount() < SplitscreenConfig.MAX_PLAYERS) {
            targetSlot = config.getPlayerCount();
        } else {
            targetSlot = SplitscreenConfig.MAX_PLAYERS - 1;
        }

        ClientGui.setScreen(client, new JoinPlayerNameScreen(ClientGui.screen(client), targetSlot, sdlIndex, deviceName));
    }

    private static void clearPrompt() {
        pendingDeviceIndex = -1;
        pendingDeviceName = "";
        promptAgeTicks = 0;
    }
}
