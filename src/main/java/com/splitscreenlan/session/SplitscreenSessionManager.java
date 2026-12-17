package com.splitscreenlan.session;

import com.splitscreenlan.config.SplitscreenConfig;
import com.splitscreenlan.input.InputRouter;
import com.splitscreenlan.viewport.ViewportManager;

/**
 * Coordinates the lifecycle of 2-4 local split-screen player slots inside a single Minecraft window.
 */
public final class SplitscreenSessionManager {
    private final SplitscreenConfig config;
    private final ViewportManager viewportManager;
    private final InputRouter inputRouter;
    private final LanSplitscreenBridge lanBridge;
    private final SplitscreenUdpCoordinator udpCoordinator;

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
    }

    public LanSplitscreenBridge getLanBridge() {
        return lanBridge;
    }

    public SplitscreenUdpCoordinator getUdpCoordinator() {
        return udpCoordinator;
    }

    public ViewportManager getViewportManager() {
        return viewportManager;
    }

    public InputRouter getInputRouter() {
        return inputRouter;
    }
}
