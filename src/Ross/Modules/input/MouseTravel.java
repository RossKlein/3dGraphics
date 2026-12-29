package Ross.Modules.input;

/**
 * How far the mouse has moved since the program started, in pixels to the right and down. Being a total, two readings tell
 * what was moved between them, however many others read it as well.
 */
public record MouseTravel(double x, double y) {

    public static final MouseTravel NONE = new MouseTravel(0, 0);

    /** Pixels moved to the right since an earlier reading. */
    public float rightSince(MouseTravel earlier) { return (float) (x - earlier.x); }

    /** Pixels moved down since an earlier reading. */
    public float downSince(MouseTravel earlier) { return (float) (y - earlier.y); }
}
