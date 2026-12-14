package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.client.ControllerJoinPromptManager;
import com.splitscreenlan.client.SplitscreenWindowController;
import com.splitscreenlan.config.InputDeviceType;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Watches a guest window right after it is launched and rolls the session back if it never shows up.
 *
 * <p>Rules the author asked for:</p>
 * <ul>
 *   <li>Second window fails → split-screen switches itself off, exactly as if the game had just
 *       started, instead of leaving a half-broken two-player state.</li>
 *   <li>Third or fourth window fails → that player slot is emptied and has to join again from
 *       scratch, which is what registers their name.</li>
 * </ul>
 */
public final class GuestLaunchWatchdog {

    /** Grace period before a dead child process counts as a failed launch. */
    private static final int PROCESS_DEATH_GRACE_TICKS = 20 * 6;
    /** Give up entirely after this long even if the process is still alive. */
    private static final int HARD_TIMEOUT_TICKS = 20 * 75;

    private static int watchedSlot = -1;
    private static int elapsedTicks = 0;

    private GuestLaunchWatchdog() {
    }

    public static void watch(int slot) {
        watchedSlot = slot;
        elapsedTicks = 0;
    }

    public static boolean isWatching() {
        return watchedSlot >= 0;
    }

    public static void tick(Minecraft client) {
        if (watchedSlot < 0) {
            return;
        }
        elapsedTicks++;

        var udp = SplitscreenLanClient.getSessionManager().getUdpCoordinator();
        if (udp.getPeerSlots().contains(watchedSlot)) {
            // The window connected: nothing to do.
            watchedSlot = -1;
            elapsedTicks = 0;
            return;
        }

        boolean processAlive = SplitscreenInstanceLauncher.isSlotRunning(watchedSlot);
        if (!processAlive && elapsedTicks > PROCESS_DEATH_GRACE_TICKS) {
            abort(client, "window closed before it connected");
            return;
        }
        if (elapsedTicks > HARD_TIMEOUT_TICKS) {
            abort(client, "window did not connect in time");
        }
    }

    /**
     * Rollback path shared by the watchdog and by a launch that failed on the spot.
     */
    public static void abort(Minecraft client, String reason) {
        int slot = watchedSlot;
        watchedSlot = -1;
        elapsedTicks = 0;
        rollback(client, slot, reason);
    }

    /**
     * Called when the launcher reports a failure immediately; no watchdog window needed.
     */
    public static void abortNow(Minecraft client, int slot, String reason) {
        watchedSlot = -1;
        elapsedTicks = 0;
        rollback(client, slot, reason);
    }

    private static void rollback(Minecraft client, int slot, String reason) {
        if (slot < 0) {
            return;
        }

        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        String name = config.getProfile(slot).getPlayerName();

        SplitscreenInstanceLauncher.stopSlot(slot);
        ControllerJoinPromptManager.clearLaunchingBanner();

        if (slot <= 1) {
            // Second window failed: behave like a freshly started game.
            config.setSplitscreenEnabled(false);
            config.setPlayerCount(SplitscreenConfig.MIN_PLAYERS);
            clearProfile(config, 1);
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] guest P2 failed ({}); split-screen disabled", reason);
            message(client, "Player 2 window failed - split-screen turned off");
        } else {
            // Third or fourth window failed: that slot goes back to empty and must join again.
            config.setPlayerCount(Math.max(SplitscreenConfig.MIN_PLAYERS, slot));
            clearProfile(config, slot);
            SplitscreenLanClient.LOGGER.warn("[splitscreen-lan] guest P{} failed ({}); slot emptied",
                    slot + 1, reason);
            message(client, "Player " + (slot + 1) + " window failed - the slot is empty again, join again to register");
        }

        SplitscreenLanClient.getConfigManager().save();
        SplitscreenWindowController.syncWindowLayout(client);
    }

    private static void clearProfile(SplitscreenConfig config, int slot) {
        PlayerInputProfile profile = config.getProfile(slot);
        profile.setPlayerName("");
        profile.setDeviceType(InputDeviceType.UNASSIGNED);
        profile.setSdlDeviceIndex(-1);
        profile.getButtonBindings().clear();
    }

    private static void message(Minecraft client, String text) {
        if (client != null && client.player != null) {
            client.player.sendOverlayMessage(Component.literal(text));
        }
    }
}
