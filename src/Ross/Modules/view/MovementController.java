package Ross.Modules.view;

import Ross.Modules.input.InputState;

/** How input moves the camera. Each world picks the one it wants. */
public interface MovementController {

    /** What a player has to know to use it. */
    enum Kind {
        FREE("Free"), WALK("Walking"), BIRD("Bird"), ORBIT("Orbit"), LED("Led");

        public final String title;

        Kind(String title) { this.title = title; }
    }

    /**
     * @param camera  the previous camera
     * @param seconds time to move for
     * @param in      what is in its way
     * @return the camera after that time
     */
    Camera move(Camera camera, InputState input, double seconds, Obstacles in);

    /**
     * What a frame shows of mouse movement that no tick has seen yet. The next tick gets the same movement, so this has to
     * turn the camera just as {@link #move} will, and may change nothing in here. Render thread.
     *
     * @param camera of the newest tick
     * @param mouseX pixels moved to the right since that tick
     * @param mouseY pixels moved down
     */
    default Camera look(Camera camera, float mouseX, float mouseY) { return camera; }

    /** Whether a frame shows the camera on its way from tick to tick. Not if its place follows from where it looks. */
    default boolean glides() { return true; }

    /** What leads the camera, or null if the player does, so that it goes from tick to tick. From any thread. */
    default Led led() { return null; }

    /**
     * Has a sequence take the camera, from its beginning. Update thread.
     *
     * @return false if this never gives it away
     */
    default boolean lead(Led led) { return false; }

    /** World units per second that it moves at, or 0 if it has no speed. From any thread. */
    default float speed() { return 0; }

    /** From any thread. */
    default Kind kind() { return Kind.FREE; }
}
