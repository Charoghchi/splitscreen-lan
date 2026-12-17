package com.splitscreenlan.client;

import com.splitscreenlan.SplitscreenLanClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;

import java.lang.reflect.Field;

/**
 * Keeps guest windows cheap so two full game clients can share one machine.
 *
 * <p>Two clients rendering an unlimited frame rate at full render distance is what made the
 * frame rate collapse as soon as a second window opened. Guests therefore get a frame-rate cap and
 * a shorter render distance. Both values are borrowed in memory, exactly like the music gate, and
 * handed back when the window stops being a guest or when the game closes.</p>
 */
public final class GuestPerformance {

    private static final int GUEST_FPS_CAP = 60;
    private static final int GUEST_MAX_RENDER_DISTANCE = 8;

    private static boolean applied = false;
    private static int savedFpsLimit = -1;
    private static int savedRenderDistance = -1;

    private GuestPerformance() {
    }

    public static void tick(Minecraft client) {
        if (client == null || client.options == null) {
            return;
        }
        boolean isGuest = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot() > 0
                && SplitscreenLanClient.getConfig().isSplitscreenEnabled();

        OptionInstance<Integer> fps = integerOption(client.options, "framerate");
        OptionInstance<Integer> distance = integerOption(client.options, "renderdistance");

        if (isGuest && !applied) {
            if (fps != null) {
                savedFpsLimit = fps.get();
                int target = (savedFpsLimit <= 0 || savedFpsLimit > GUEST_FPS_CAP) ? GUEST_FPS_CAP : savedFpsLimit;
                fps.set(target);
            }
            if (distance != null) {
                savedRenderDistance = distance.get();
                if (savedRenderDistance > GUEST_MAX_RENDER_DISTANCE) {
                    distance.set(GUEST_MAX_RENDER_DISTANCE);
                }
            }
            applied = true;
            SplitscreenLanClient.LOGGER.info("[splitscreen-lan] guest window: fps capped at {} and render distance at {}",
                    GUEST_FPS_CAP, GUEST_MAX_RENDER_DISTANCE);
        } else if (!isGuest && applied) {
            restore(client);
        }
    }

    /**
     * 26.x keeps the frame-rate and render-distance options private, so they are read by field type
     * and name fragment instead of by name. Returns null when the field is not there, and the caller
     * simply does nothing.
     */
    @SuppressWarnings("unchecked")
    private static OptionInstance<Integer> integerOption(Options options, String nameFragment) {
        if (options == null) {
            return null;
        }
        for (Field field : options.getClass().getDeclaredFields()) {
            if (!OptionInstance.class.isAssignableFrom(field.getType())) {
                continue;
            }
            if (!field.getName().toLowerCase(java.util.Locale.ROOT).replace("_", "").contains(nameFragment)) {
                continue;
            }
            try {
                field.setAccessible(true);
                Object value = field.get(options);
                if (value instanceof OptionInstance<?> option) {
                    return (OptionInstance<Integer>) option;
                }
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    public static void restore(Minecraft client) {
        if (!applied || client == null || client.options == null) {
            return;
        }
        applied = false;
        OptionInstance<Integer> fps = integerOption(client.options, "framerate");
        if (savedFpsLimit >= 0 && fps != null) {
            fps.set(savedFpsLimit);
        }
        OptionInstance<Integer> distance = integerOption(client.options, "renderdistance");
        if (savedRenderDistance >= 0 && distance != null) {
            distance.set(savedRenderDistance);
        }
        savedFpsLimit = -1;
        savedRenderDistance = -1;
    }
}
