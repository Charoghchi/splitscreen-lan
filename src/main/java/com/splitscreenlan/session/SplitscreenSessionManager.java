package com.splitscreenlan.session;

import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.input.InputRouter;
import com.splitscreenlan.viewport.ViewportManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Coordinates the lifecycle of 2-4 local split-screen player slots inside a single Minecraft window.
 */
public final class SplitscreenSessionManager {
    private final SplitscreenConfig config;
    private final ViewportManager viewportManager;
    private final InputRouter inputRouter;
    private final LanSplitscreenBridge lanBridge;
    private final SplitscreenUdpCoordinator udpCoordinator;
    private final InProcessSessionManager inProcessSessionManager;
    private final List<PlayerSlot> slots;

    public SplitscreenSessionManager(
            SplitscreenConfig config,
            ViewportManager viewportManager,
            InputRouter inputRouter
    ) {
        this.config = config;
        this.viewportManager = viewportManager;
        this.inputRouter = inputRouter;
        this.lanBridge = new LanSplitscreenBridge();
        this.udpCoordinator = new SplitscreenUdpCoordinator();
        this.udpCoordinator.start();
        this.inProcessSessionManager = new InProcessSessionManager();
        List<PlayerSlot> list = new ArrayList<>(SplitscreenConfig.MAX_PLAYERS);
        for (int i = 0; i < SplitscreenConfig.MAX_PLAYERS; i++) {
            list.add(new PlayerSlot(i));
        }
        this.slots = Collections.unmodifiableList(list);
    }

    public InProcessSessionManager getInProcessSessionManager() {
        return inProcessSessionManager;
    }

    public LanSplitscreenBridge getLanBridge() {
        return lanBridge;
    }

    public SplitscreenUdpCoordinator getUdpCoordinator() {
        return udpCoordinator;
    }

    public List<PlayerSlot> getActiveSlots() {
        int count = config.isSplitscreenEnabled() ? config.getPlayerCount() : 1;
        return slots.subList(0, count);
    }

    public PlayerSlot getSlot(int index) {
        int clamped = Math.max(0, Math.min(SplitscreenConfig.MAX_PLAYERS - 1, index));
        return slots.get(clamped);
    }

    public ViewportManager getViewportManager() {
        return viewportManager;
    }

    public InputRouter getInputRouter() {
        return inputRouter;
    }
}
