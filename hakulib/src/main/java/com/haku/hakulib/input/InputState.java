package com.haku.hakulib.input;

/**
 * Normalized input snapshot for a single player/device tick.
 */
public final class InputState {
    public float moveForward;
    public float moveStrafe;
    public float lookDeltaX;
    public float lookDeltaY;
    public boolean jump;
    public boolean sneak;
    public boolean sprint;
    public boolean attack;
    public boolean useItem;
    public boolean swapOffhand;
    public boolean openInventory;
    public boolean dropItem;
    public boolean togglePerspective;
    public boolean pauseMenu;
    public int hotbarDelta;

    public void resetFrameDeltas() {
        this.lookDeltaX = 0.0f;
        this.lookDeltaY = 0.0f;
        this.hotbarDelta = 0;
        this.dropItem = false;
        this.togglePerspective = false;
        this.pauseMenu = false;
        this.swapOffhand = false;
        this.openInventory = false;
    }

    public void clearAll() {
        this.moveForward = 0.0f;
        this.moveStrafe = 0.0f;
        this.lookDeltaX = 0.0f;
        this.lookDeltaY = 0.0f;
        this.jump = false;
        this.sneak = false;
        this.sprint = false;
        this.attack = false;
        this.useItem = false;
        this.swapOffhand = false;
        this.openInventory = false;
        this.dropItem = false;
        this.togglePerspective = false;
        this.pauseMenu = false;
        this.hotbarDelta = 0;
    }
}
