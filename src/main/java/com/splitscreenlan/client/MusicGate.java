package com.splitscreenlan.client;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.sounds.SoundSource;

/**
 * Silences background music in the guest windows so one world does not play four songs at once.
 *
 * <p>The sound source volume is changed <b>in memory only</b>: the player's own music setting is
 * stored before the first mute and put back when this window is no longer a guest, and again when
 * the game shuts down, so nothing is ever written to {@code options.txt} on the player's behalf.</p>
 */
public final class MusicGate {

    private static boolean muted = false;
    private static double savedVolume = -1.0d;

    private MusicGate() {
    }

    public static void tick(Minecraft client) {
        if (client == null || client.options == null) {
            return;
        }
        boolean isGuest = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot() > 0
                && SplitscreenLanClient.getConfig().isSplitscreenEnabled();

        OptionInstance<Double> music = client.options.getSoundSourceOptionInstance(SoundSource.MUSIC);
        if (music == null) {
            return;
        }

        if (isGuest && !muted) {
            savedVolume = music.get();
            music.set(0.0d);
            muted = true;
            SplitscreenLanClient.LOGGER.info("[splitscreen-lan] guest window: music muted (host keeps the soundtrack)");
        } else if (!isGuest && muted) {
            unmute(music);
        }
    }

    /**
     * Restores the player's own volume; called when the window stops being a guest and on shutdown.
     */
    public static void restore(Minecraft client) {
        if (client == null || client.options == null || !muted) {
            return;
        }
        unmute(client.options.getSoundSourceOptionInstance(SoundSource.MUSIC));
    }

    private static void unmute(OptionInstance<Double> music) {
        muted = false;
        if (music != null && savedVolume >= 0.0d) {
            music.set(savedVolume);
        }
        savedVolume = -1.0d;
    }
}
