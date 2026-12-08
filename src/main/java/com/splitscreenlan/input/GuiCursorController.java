package com.splitscreenlan.input;

import com.haku.hakulib.HakuLib;
import com.haku.hakulib.input.InputState;
import com.haku.hakulib.input.SdlGamepadManager;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.compat.ClientGui;
import com.splitscreenlan.compat.ScreenMouseBridge;
import com.splitscreenlan.config.PlayerInputProfile;
import com.splitscreenlan.config.SplitscreenConfig;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Virtual gamepad mouse for controller-only players.
 *
 * <p>While any GUI is open, the right stick drives a software cursor that is injected into the
 * current {@link Screen} through {@link ScreenMouseBridge}, so a controller player can hover,
 * click, right-click, drag, scroll and quick-move stacks without ever touching a real mouse.
 * The hardware pointer is hidden per-window by HakuLib while the virtual cursor is in charge.</p>
 *
 * <p>Rendering + per-frame updates are driven by Fabric's {@code ScreenEvents.afterExtract}, which
 * runs once per rendered frame (60/120/144+ Hz), so the cursor is as smooth as the camera.</p>
 */
public final class GuiCursorController {
    /** Scaled GUI pixels per second at full right-stick deflection with 1.0 sensitivity. */
    private static final double CURSOR_PIXELS_PER_SECOND = 620.0D;
    /** Look unit → pixels factor. look delta is rx * sensitivity * 6.0 per tick. */
    private static final double PIXELS_PER_LOOK_UNIT = CURSOR_PIXELS_PER_SECOND / (6.0D * 20.0D);
    private static final long SCROLL_REPEAT_NANOS = 110_000_000L;
    private static final long QUICK_MOVE_REPEAT_NANOS = 260_000_000L;
    private static final long FRAME_FRESH_NANOS = 250_000_000L;

    /** Bitmap arrow: 'B' outline, 'W' fill, '.' transparent. One character = one scaled GUI pixel. */
    private static final String[] CURSOR_SHAPE = {
            "B.........",
            "BB........",
            "BWB.......",
            "BWWB......",
            "BWWWB.....",
            "BWWWWB....",
            "BWWWWWB...",
            "BWWWWWWB..",
            "BWWWWWWWB.",
            "BWWWWBBBBB",
            "BWWBWB....",
            "BWB.BWB...",
            "BB..BWB...",
            "B....BB..."
    };

    private static final int OUTLINE_COLOR = 0xFF000000;
    private static final int FILL_COLOR = 0xFFFFFFFF;
    private static final int PRESSED_FILL_COLOR = 0xFF9BE89B;

    private static Screen activeScreen;
    private static double cursorX;
    private static double cursorY;
    private static boolean leftDown;
    private static boolean rightDown;
    private static double pressX;
    private static double pressY;
    private static long lastFrameNanos;
    private static long lastHandledNanos;
    private static long lastScrollNanos;
    private static long lastQuickMoveNanos;
    private static boolean suppressed;
    private static boolean hintShown;
    private static boolean hardwarePointerHidden;
    private static boolean physicalMouseSeen;
    private static Screen lastGateScreen;
    private static int lastRealMouseX = Integer.MIN_VALUE;
    private static int lastRealMouseY = Integer.MIN_VALUE;

    private GuiCursorController() {
    }

    /**
     * Hooks the virtual cursor into every screen (ours and other mods'), without Mixins.
     */
    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tickProgress) ->
                    frame(client, s, graphics, mouseX, mouseY));
            ScreenEvents.remove(screen).register(removed -> onScreenClosed(removed));
        });
    }

    /**
     * Temporarily disables clicks (used by the button-remapping screen while it waits for a button).
     */
    public static void setSuppressed(boolean value) {
        suppressed = value;
    }

    private static void onScreenClosed(Screen screen) {
        if (screen != null && screen == activeScreen) {
            releaseButtons();
            activeScreen = null;
            lastFrameNanos = 0L;
            lastRealMouseX = Integer.MIN_VALUE;
            lastRealMouseY = Integer.MIN_VALUE;
            physicalMouseSeen = false;
        }
        suppressed = false;
        setPointerHidden(false);
    }

    /**
     * Fallback path: called from the 20 TPS input applier in case a screen never fires the render event.
     */
    public static void tickFallback(Minecraft client) {
        long now = System.nanoTime();
        if (now - lastHandledNanos < FRAME_FRESH_NANOS) {
            return;
        }
        if (client == null) {
            return;
        }
        Screen screen = ClientGui.screen(client);
        if (screen == null) {
            return;
        }
        frame(client, screen, null, Integer.MIN_VALUE, Integer.MIN_VALUE);
    }

    private static void frame(Minecraft client, Screen screen, GuiGraphicsExtractor graphics, int realMouseX, int realMouseY) {
        if (client == null || screen == null) {
            return;
        }

        SplitscreenConfig config = SplitscreenLanClient.getConfig();
        if (config == null || !config.isSplitscreenEnabled()) {
            endSession();
            return;
        }

        int slot = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        PlayerInputProfile profile = config.getProfile(slot);
        // Any player who has a controller bound gets the virtual cursor - even a mixed
        // "keyboard & mouse + controller" setup, so the pad can always drive menus.
        if (profile.getSdlDeviceIndex() < 0) {
            if (lastGateScreen != screen) {
                lastGateScreen = screen;
                SplitscreenLanClient.LOGGER.info(
                        "Virtual cursor off: slot {} has no controller bound (device index {}), input type {}",
                        slot, profile.getSdlDeviceIndex(), profile.getDeviceType());
            }
            endSession();
            return;
        }
        if (!ScreenMouseBridge.isUsable()) {
            endSession();
            return;
        }

        if (activeScreen != screen) {
            beginSession(client, screen);
        }

        long now = System.nanoTime();
        double dt = (lastFrameNanos == 0L)
                ? 0.016D
                : Math.min(0.1D, Math.max(0.001D, (now - lastFrameNanos) / 1_000_000_000.0D));
        lastFrameNanos = now;
        lastHandledNanos = now;

        detectPhysicalMouse(realMouseX, realMouseY);

        InputState state = SplitscreenLanClient.getInputRouter().getState(slot);
        SdlGamepadManager pads = HakuLib.getGamepadManager();
        int device = profile.getSdlDeviceIndex();

        int width = ScreenMouseBridge.width(screen);
        int height = ScreenMouseBridge.height(screen);

        // 1. Move the virtual cursor with the right stick (smooth, frame-rate independent)
        cursorX += state.lookDeltaX * PIXELS_PER_LOOK_UNIT * 20.0D * dt;
        cursorY += state.lookDeltaY * PIXELS_PER_LOOK_UNIT * 20.0D * dt;
        cursorX = Math.max(0.0D, Math.min(width - 1.0D, cursorX));
        cursorY = Math.max(0.0D, Math.min(height - 1.0D, cursorY));

        // Always report the position so hover states / slot highlighting / tooltips follow it
        ScreenMouseBridge.move(screen, cursorX, cursorY);

        boolean leftHeld = !suppressed && (pads.isButtonPressed(device, profile.getBinding("cursor_click", 0))
                || state.attack);
        boolean rightHeld = !suppressed && pads.isButtonPressed(device, profile.getBinding("cursor_right_click", 2));

        // 2. Left click / hold / drag
        if (leftHeld && !leftDown) {
            ScreenMouseBridge.click(screen, cursorX, cursorY, 0);
            leftDown = true;
            pressX = 0.0D;
            pressY = 0.0D;
        } else if (leftHeld) {
            pressX += state.lookDeltaX * PIXELS_PER_LOOK_UNIT * 20.0D * dt;
            pressY += state.lookDeltaY * PIXELS_PER_LOOK_UNIT * 20.0D * dt;
            ScreenMouseBridge.drag(screen, cursorX, cursorY, 0, pressX, pressY);
        } else if (leftDown) {
            ScreenMouseBridge.release(screen, cursorX, cursorY, 0);
            leftDown = false;
        }

        // 3. Right click (split stacks, place one item per slot while held, secondary action)
        if (rightHeld && !rightDown) {
            ScreenMouseBridge.click(screen, cursorX, cursorY, 1);
            rightDown = true;
        } else if (rightHeld) {
            ScreenMouseBridge.drag(screen, cursorX, cursorY, 1, 0.0D, 0.0D);
        } else if (rightDown) {
            ScreenMouseBridge.release(screen, cursorX, cursorY, 1);
            rightDown = false;
        }

        // 4. Scroll with LB / RB (lists, creative tabs, hovered slot stack)
        if (!suppressed) {
            int scrollDir = 0;
            if (pads.isButtonPressed(device, profile.getBinding("scroll_up", 10))) {
                scrollDir += 1;
            }
            if (pads.isButtonPressed(device, profile.getBinding("scroll_down", 9))) {
                scrollDir -= 1;
            }
            if (scrollDir != 0) {
                if (lastScrollNanos == 0L || now - lastScrollNanos >= SCROLL_REPEAT_NANOS) {
                    ScreenMouseBridge.scroll(screen, cursorX, cursorY, scrollDir);
                    lastScrollNanos = now;
                }
            } else {
                lastScrollNanos = 0L;
            }

            // 5. Quick move (console "shift click") with L3
            if (pads.isButtonPressed(device, profile.getBinding("quick_move", 7))
                    && (lastQuickMoveNanos == 0L || now - lastQuickMoveNanos >= QUICK_MOVE_REPEAT_NANOS)) {
                ScreenMouseBridge.quickMove(screen);
                lastQuickMoveNanos = now;
            }
        } else {
            lastScrollNanos = 0L;
            lastQuickMoveNanos = 0L;
        }

        // 6. Hide the hardware pointer while a controller owns this window's cursor
        setPointerHidden(!physicalMouseSeen);

        // 7. Draw the cursor on top of the screen
        if (graphics != null) {
            drawCursor(graphics, (int) Math.round(cursorX), (int) Math.round(cursorY), leftHeld);
        }
    }

    private static void beginSession(Minecraft client, Screen screen) {
        if (activeScreen != null && leftDown) {
            ScreenMouseBridge.release(activeScreen, cursorX, cursorY, 0);
        }
        activeScreen = screen;
        leftDown = false;
        rightDown = false;
        pressX = 0.0D;
        pressY = 0.0D;
        lastFrameNanos = 0L;
        lastScrollNanos = 0L;
        lastQuickMoveNanos = 0L;
        physicalMouseSeen = false;
        lastRealMouseX = Integer.MIN_VALUE;
        lastRealMouseY = Integer.MIN_VALUE;
        cursorX = ScreenMouseBridge.width(screen) / 2.0D;
        cursorY = ScreenMouseBridge.height(screen) / 2.0D;

        SplitscreenLanClient.LOGGER.debug("Virtual cursor active on {}", screen.getClass().getSimpleName());

        // One-time console hint so nobody has to guess the menu buttons
        if (!hintShown && !suppressed && client != null && client.player != null) {
            hintShown = true;
            client.player.sendOverlayMessage(Component.translatable("hint.splitscreen-lan.controller_mouse"));
        }
    }

    private static void endSession() {
        if (activeScreen != null) {
            releaseButtons();
            activeScreen = null;
        }
        lastFrameNanos = 0L;
        lastRealMouseX = Integer.MIN_VALUE;
        lastRealMouseY = Integer.MIN_VALUE;
        physicalMouseSeen = false;
        setPointerHidden(false);
    }

    private static void releaseButtons() {
        if (activeScreen != null) {
            if (leftDown) {
                ScreenMouseBridge.release(activeScreen, cursorX, cursorY, 0);
            }
            if (rightDown) {
                ScreenMouseBridge.release(activeScreen, cursorX, cursorY, 1);
            }
        }
        leftDown = false;
        rightDown = false;
    }

    private static void detectPhysicalMouse(int realMouseX, int realMouseY) {
        if (realMouseX == Integer.MIN_VALUE && realMouseY == Integer.MIN_VALUE) {
            return;
        }
        if (lastRealMouseX == Integer.MIN_VALUE) {
            lastRealMouseX = realMouseX;
            lastRealMouseY = realMouseY;
            return;
        }
        if (realMouseX != lastRealMouseX || realMouseY != lastRealMouseY) {
            // Someone is using a real mouse in this window: never hide their pointer.
            physicalMouseSeen = true;
        }
    }

    private static void setPointerHidden(boolean hide) {
        if (hardwarePointerHidden == hide) {
            return;
        }
        HakuLib.getCursorController().setCursorVisible(!hide);
        hardwarePointerHidden = hide;
    }

    private static void drawCursor(GuiGraphicsExtractor graphics, int x, int y, boolean pressed) {
        int fill = pressed ? PRESSED_FILL_COLOR : FILL_COLOR;
        for (int row = 0; row < CURSOR_SHAPE.length; row++) {
            String line = CURSOR_SHAPE[row];
            for (int col = 0; col < line.length(); col++) {
                char pixel = line.charAt(col);
                if (pixel == '.') {
                    continue;
                }
                int color = (pixel == 'B') ? OUTLINE_COLOR : fill;
                graphics.fill(x + col, y + row, x + col + 1, y + row + 1, color);
            }
        }
    }
}
