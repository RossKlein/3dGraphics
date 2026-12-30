package Ross.Modules.view;

import Ross.Modules.input.InputState;
import org.lwjgl.glfw.GLFW;

/** A speed that the player changes by holding [ and ]. Update thread, but for {@link #speed}. */
final class Pace {

    /** Seconds of holding a bracket that halve or double the speed. */
    private static final double DOUBLING = 0.7;

    private final float least, most;

    private volatile float speed;

    /** All in metres per second. */
    Pace(float speed, float least, float most) {
        this.least = least;
        this.most  = most;
        set(speed);
    }

    /** From any thread. */
    float speed() { return speed; }

    void set(float wanted) { speed = Math.max(least, Math.min(most, wanted)); }

    void change(InputState input, double seconds) {
        int change = (input.isKeyDown(GLFW.GLFW_KEY_RIGHT_BRACKET) ? 1 : 0)
                   - (input.isKeyDown(GLFW.GLFW_KEY_LEFT_BRACKET) ? 1 : 0);
        if (change != 0) set((float) (speed * Math.pow(2, change * seconds / DOUBLING)));
    }
}