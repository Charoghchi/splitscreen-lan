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
    private static final double CURSOR_PIXELS_PER_SECOND = 760.0D;
    private static final long SCROLL_REPEAT_NANOS = 110_000_000L;
    private static final long QUICK_MOVE_REPEAT_NANOS = 260_000_000L;
    private static final long FRAME_FRESH_NANOS = 250_000_000L;

    /** Star geometry: arm length in scaled GUI pixels (matches the console cursor look). */
    private static final int STAR_ARM = 6;

    private static final int STAR_CORE_COLOR = 0xFFFFFFFF;
    private static final int STAR_PRESSED_COLOR = 0xFFB9FFB9;
    private static final int STAR_GLOW_COLOR = 0x55FFFFFF;
    private static final int STAR_PRESSED_GLOW_COLOR = 0x6650FF50;
    private static final int STAR_SHADOW_COLOR = 0x66000000;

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
    private static boolean activitySeen;
    private static Screen lastGateScreen;
    private static final InputState GUI_STATE = new InputState();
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
        setPointerHidden(false, false);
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

        // Only inside a loaded world, and only for the guest windows (players 2..4): the title
        // screen, the main menu and player 1's window keep the normal mouse untouched.
        if (client.level == null) {
            endSession();
            return;
        }

        int slot = SplitscreenLanClient.getSessionManager().getUdpCoordinator().getAssignedSlot();
        if (slot < 1) {
            endSession();
            return;
        }
        PlayerInputProfile profile = config.getProfile(slot);
        SdlGamepadManager pads = HakuLib.getGamepadManager();

        // Prefer the controller configured for this player slot, but never stay dead when the
        // config has no device index yet: any pad connected to this instance can drive the cursor.
        int device = profile.getSdlDeviceIndex();
        if (device < 0 && !pads.getConnectedGamepads().isEmpty()) {
            device = 0;
        }
        if (device < 0) {
            if (lastGateScreen != screen) {
                lastGateScreen = screen;
                SplitscreenLanClient.LOGGER.info(
                        "Virtual cursor off: no controller connected in this window (slot {} device {}, type {})",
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

        // The real mouse takes over again: hand control back and stay quiet until the pad is used.
        if (physicalMouseSeen) {
            physicalMouseSeen = false;
            activitySeen = false;
            lastRealMouseX = Integer.MIN_VALUE;
            lastRealMouseY = Integer.MIN_VALUE;
            releaseButtons();
            setPointerHidden(false, true);
            return;
        }

        // Fresh, frame-rate poll of the pad so the cursor stays smooth and never depends on
        // the router (which does not poll keyboard/mouse-configured slots at all).
        pads.pollDevice(device, profile.getDeadzone(), profile.getLookSensitivity(), profile.isInvertY(), GUI_STATE);
        InputState state = GUI_STATE;

        // The controller cursor only appears once a controller button is actually pressed, so
        // menus, the title screen and the desktop keep the normal mouse until then.
        if (hasButtonActivity(state)) {
            activitySeen = true;
        }
        if (!activitySeen) {
            setPointerHidden(false, false);
            return;
        }

        int width = ScreenMouseBridge.width(screen);
        int height = ScreenMouseBridge.height(screen);

        // 1. Move the virtual cursor with the left stick
        double sensitivity = profile.getLookSensitivity();
        // Only the LEFT stick moves the cursor - the right stick stays dedicated to the camera
        // and to D-pad style navigation, exactly like the console layout.
        double stickX = clampUnit(-state.moveStrafe * sensitivity);
        double stickY = clampUnit(-state.moveForward * sensitivity);
        cursorX += stickX * CURSOR_PIXELS_PER_SECOND * dt;
        cursorY += stickY * CURSOR_PIXELS_PER_SECOND * dt;
        cursorX = Math.max(0.0D, Math.min(width - 1.0D, cursorX));
        cursorY = Math.max(0.0D, Math.min(height - 1.0D, cursorY));

        // Always report the position so hover states / slot highlighting / tooltips follow it
        ScreenMouseBridge.move(screen, cursorX, cursorY);

        boolean leftHeld = !suppressed && (pads.isButtonPressed(device, profile.getBinding("cursor_click", 0))
                || pads.isButtonPressed(device, 0)
                || state.jump
                || state.attack);
        boolean rightHeld = !suppressed && (pads.isButtonPressed(device, profile.getBinding("cursor_right_click", 2))
                || pads.isButtonPressed(device, 2)
                || state.swapOffhand);

        // 2. Left click / hold / drag
        if (leftHeld && !leftDown) {
            ScreenMouseBridge.click(screen, cursorX, cursorY, 0);
            leftDown = true;
            pressX = 0.0D;
            pressY = 0.0D;
        } else if (leftHeld) {
            pressX += stickX * CURSOR_PIXELS_PER_SECOND * dt;
            pressY += stickY * CURSOR_PIXELS_PER_SECOND * dt;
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
            if (pads.isButtonPressed(device, profile.getBinding("scroll_up", 10))
                    || pads.isButtonPressed(device, 10)) {
                scrollDir += 1;
            }
            if (pads.isButtonPressed(device, profile.getBinding("scroll_down", 9))
                    || pads.isButtonPressed(device, 9)) {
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
            if ((pads.isButtonPressed(device, profile.getBinding("quick_move", 7)) || pads.isButtonPressed(device, 7))
                    && (lastQuickMoveNanos == 0L || now - lastQuickMoveNanos >= QUICK_MOVE_REPEAT_NANOS)) {
                ScreenMouseBridge.quickMove(screen);
                lastQuickMoveNanos = now;
            }
        } else {
            lastScrollNanos = 0L;
            lastQuickMoveNanos = 0L;
        }

        // 6. Hide the hardware pointer while a controller owns this window's cursor
        setPointerHidden(true, true);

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
        activitySeen = false;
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
        setPointerHidden(false, false);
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

    /** True when any configured controller button is held - used to reveal the cursor lazily. */
    private static boolean hasButtonActivity(InputState state) {
        return state.jump || state.sneak || state.swapOffhand || state.openInventory
                || state.dropItem || state.togglePerspective || state.pauseMenu
                || state.attack || state.useItem || state.sprint;
    }

    private static double clampUnit(double value) {
        return Math.max(-1.0D, Math.min(1.0D, value));
    }

    private static void setPointerHidden(boolean hide, boolean reassert) {
        if (hardwarePointerHidden != hide || reassert) {
            // Re-assert every frame: Minecraft re-shows the SDL cursor whenever it re-grabs the
            // mouse, so a one-shot hide is not enough.
            HakuLib.getCursorController().setCursorVisible(!hide);
            hardwarePointerHidden = hide;
        }
    }

    /**
     * Console-style cursor: a small four-point star with a soft glow, drawn from the same
     * primitive Minecraft uses for its HUD (no textures, no Mixins).
     */
    private static void drawCursor(GuiGraphicsExtractor graphics, int x, int y, boolean pressed) {
        int core = pressed ? STAR_PRESSED_COLOR : STAR_CORE_COLOR;
        int glow = pressed ? STAR_PRESSED_GLOW_COLOR : STAR_GLOW_COLOR;
        int arm = STAR_ARM;

        // Soft corner glow so the star never disappears on light grey inventory slots
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (dx == 0 || dy == 0) {
                    continue;
                }
                graphics.fill(x + dx, y + dy, x + dx + 1, y + dy + 1, glow);
            }
        }

        // Drop shadow one pixel down-right, then the crisp star on top
        drawStar(graphics, x + 1, y + 1, arm, STAR_SHADOW_COLOR);
        drawStar(graphics, x, y, arm, core);
    }

    private static void drawStar(GuiGraphicsExtractor graphics, int x, int y, int arm, int color) {
        graphics.fill(x - arm, y, x + arm + 1, y + 1, color);
        graphics.fill(x, y - arm, x + 1, y + arm + 1, color);
        graphics.fill(x - 1, y - 1, x + 2, y + 2, color);
        graphics.fill(x - 2, y, x + 3, y + 1, color);
        graphics.fill(x, y - 2, x + 1, y + 3, color);
    }
}
