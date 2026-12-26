package com.icytower.duo.engine;

/**
 * Per-tick input snapshot for a player.
 */
public final class PlayerInput {
    public boolean left;
    public boolean right;
    public boolean jumpHeld;
    public boolean jumpJustPressed;

    public void clearEdge() {
        jumpJustPressed = false;
    }

    public void reset() {
        left = false;
        right = false;
        jumpHeld = false;
        jumpJustPressed = false;
    }
}
