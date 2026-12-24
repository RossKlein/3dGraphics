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

    /** World units per second that the camera flies at now, or 0 if it does not fly. From any thread. */
    default float speed() { return 0; }
}
