package com.splitscreenlan.input;

/**
 * Normalized per-player input snapshot for a single tick/frame.
 * Populated either from Keyboard/Mouse or from an SDL Gamepad/Controller.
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
    public int hotbarDelta;

    public void resetFrameDeltas() {
        this.lookDeltaX = 0.0f;
        this.lookDeltaY = 0.0f;
        this.hotbarDelta = 0;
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
        this.hotbarDelta = 0;
    }
}
