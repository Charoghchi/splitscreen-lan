package com.splitscreenlan.viewport;

import com.haku.hakulib.viewport.ViewportRect;
import com.splitscreenlan.config.SplitscreenConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Computes viewport rectangles for 2-4 players and manages the active rendering viewport context.
 * Uses scoped context switching (try-with-resources) so vanilla and other mods always see a clean state.
 */
public final class ViewportManager {
    private final SplitscreenConfig config;
    private ViewportRect activeViewport = null;

    public ViewportManager(SplitscreenConfig config) {
        this.config = config;
    }

    public List<ViewportRect> computeViewports(int windowWidth, int windowHeight) {
        if (!config.isSplitscreenEnabled() || windowWidth <= 0 || windowHeight <= 0) {
            return Collections.singletonList(new ViewportRect(0, 0, 0, windowWidth, windowHeight));
        }

        int players = config.getPlayerCount();
        int gap = config.getDividerThicknessPx();
        LayoutMode mode = config.getLayoutMode();

        List<ViewportRect> rects = new ArrayList<>(players);

        if (players == 2) {
            if (mode == LayoutMode.VERTICAL || mode == LayoutMode.FOCUS_LEFT) {
                int halfW = (windowWidth - gap) / 2;
                rects.add(new ViewportRect(0, 0, 0, halfW, windowHeight));
                rects.add(new ViewportRect(1, halfW + gap, 0, windowWidth - halfW - gap, windowHeight));
            } else {
                int halfH = (windowHeight - gap) / 2;
                rects.add(new ViewportRect(0, 0, 0, windowWidth, halfH));
                rects.add(new ViewportRect(1, 0, halfH + gap, windowWidth, windowHeight - halfH - gap));
            }
            return rects;
        }

        if (players == 3) {
            int halfW = (windowWidth - gap) / 2;
            int halfH = (windowHeight - gap) / 2;
            if (mode == LayoutMode.FOCUS_LEFT) {
                rects.add(new ViewportRect(0, 0, 0, halfW, windowHeight));
                rects.add(new ViewportRect(1, halfW + gap, 0, windowWidth - halfW - gap, halfH));
                rects.add(new ViewportRect(2, halfW + gap, halfH + gap, windowWidth - halfW - gap, windowHeight - halfH - gap));
            } else {
                // Default 3-player: Focus Top (1 wide top, 2 bottom)
                rects.add(new ViewportRect(0, 0, 0, windowWidth, halfH));
                rects.add(new ViewportRect(1, 0, halfH + gap, halfW, windowHeight - halfH - gap));
                rects.add(new ViewportRect(2, halfW + gap, halfH + gap, windowWidth - halfW - gap, windowHeight - halfH - gap));
            }
            return rects;
        }

        // 4 players: 2x2 grid
        int halfW = (windowWidth - gap) / 2;
        int halfH = (windowHeight - gap) / 2;
        rects.add(new ViewportRect(0, 0, 0, halfW, halfH));
        rects.add(new ViewportRect(1, halfW + gap, 0, windowWidth - halfW - gap, halfH));
        rects.add(new ViewportRect(2, 0, halfH + gap, halfW, windowHeight - halfH - gap));
        rects.add(new ViewportRect(3, halfW + gap, halfH + gap, windowWidth - halfW - gap, windowHeight - halfH - gap));
        return rects;
    }

    public ViewportRect getActiveViewport() {
        return activeViewport;
    }

    public boolean isRenderingSplitViewport() {
        return activeViewport != null;
    }

    /**
     * Enters a viewport rendering scope and guarantees restoration on close.
     */
    public ViewportScope enterViewport(ViewportRect viewport) {
        ViewportRect previous = this.activeViewport;
        this.activeViewport = viewport;
        return () -> this.activeViewport = previous;
    }

    @FunctionalInterface
    public interface ViewportScope extends AutoCloseable {
        @Override
        void close();
    }
}
