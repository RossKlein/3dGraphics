package Ross.Modules.input;

/**
 * Input as one update tick sees it. Immutable, so every user of a tick sees the same keys and the same movement.
 *
 * <p>Movement is the total since the previous tick, so none is lost or counted twice when frames and ticks run at
 * different rates.
 */
public final class InputState {

    private final boolean[] keys;
    private final MouseTravel from, to;
    private final float scroll;

    /** @param keys by GLFW key code; not copied, so the caller must not change it afterwards */
    public InputState(boolean[] keys, float mouseX, float mouseY, float scroll) {
        this(keys, MouseTravel.NONE, new MouseTravel(mouseX, mouseY), scroll);
    }

    /**
     * @param from the mouse at the previous tick
     * @param to   the mouse at this one
     */
    InputState(boolean[] keys, MouseTravel from, MouseTravel to, float scroll) {
        this.keys   = keys;
        this.from   = from;
        this.to     = to;
        this.scroll = scroll;
    }

    public boolean isKeyDown(int key) {
        return key >= 0 && key < keys.length && keys[key];
    }

    /** Pixels moved to the right. */
    public float mouseX() { return to.rightSince(from); }

    /** Pixels moved down. */
    public float mouseY() { return to.downSince(from); }

    /** The mouse as this tick knows it. What it moves after that is for the next tick. */
    public MouseTravel mouse() { return to; }

    /** Wheel steps, positive away from the user. */
    public float scroll() { return scroll; }

    /** The same keys with no mouse or wheel movement. */
    public InputState withoutMotion() {
        return new InputState(keys, to, to, 0f);
    }
}
