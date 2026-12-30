package Ross.Modules.input;

/**
 * Input as one update tick sees it. Immutable, so every user of a tick sees the same keys and the same movement.
 *
 * <p>Movement is the total since the previous tick, so none is lost or counted twice when frames and ticks run at
 * different rates.
 */
public final class InputState {

    private final boolean[] keys;
    private final float mouseX, mouseY, scroll;

    /** @param keys by GLFW key code; not copied, so the caller must not change it afterwards */
    public InputState(boolean[] keys, float mouseX, float mouseY, float scroll) {
        this.keys   = keys;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.scroll = scroll;
    }

    public boolean isKeyDown(int key) {
        return key >= 0 && key < keys.length && keys[key];
    }

    /** Pixels moved to the right. */
    public float mouseX() { return mouseX; }

    /** Pixels moved down. */
    public float mouseY() { return mouseY; }

    /** Wheel steps, positive away from the user. */
    public float scroll() { return scroll; }

    /** The same keys with no mouse or wheel movement. */
    public InputState withoutMotion() {
        return new InputState(keys, 0f, 0f, 0f);
    }
}
