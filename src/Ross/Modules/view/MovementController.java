package Ross.Modules.view;

import Ross.Modules.input.InputState;

/** How input moves the camera. Each world picks the one it wants. */
public interface MovementController {

    /**
     * @param camera  the previous camera
     * @param seconds time to move for
     * @return the camera after that time
     */
    Camera move(Camera camera, InputState input, double seconds);

    /**
     * What a frame shows of mouse movement that no tick has seen yet. The next tick gets the same movement, so this has to
     * turn the camera just as {@link #move} will, and may change nothing in here. Render thread.
     *
     * @param camera of the newest tick
     * @param mouseX pixels moved to the right since that tick
     * @param mouseY pixels moved down
     */
    default Camera look(Camera camera, float mouseX, float mouseY) { return camera; }

    /** World units per second that the camera flies at now, or 0 if it does not fly. From any thread. */
    default float speed() { return 0; }
}
