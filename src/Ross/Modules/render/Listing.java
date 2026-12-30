package Ross.Modules.render;

/**
 * What one feature draws by instances in one picture, while it is worked out for the {@link FrameList}. In three steps, so that
 * several threads can do it at once: only the one in the middle needs the list itself, and so the GL thread.
 *
 * <p>Whatever {@link #pick} and {@link #write} change has to belong to this picture alone. What they share with others they may only read.
 */
public abstract class Listing {

    /** The numbers of the pictures: first the layers of the shadow map, then these. */
    public static final int SCREEN = ShadowFrame.LAYERS, PANORAMA = SCREEN + 1, PICTURES = PANORAMA + 1;
    private static final String[] NAMES = {"near shadows", "middle shadows", "far shadows", "farthest shadows", "screen", "panorama"};

    private final String name;
    /** Nanoseconds that {@link #pick} took the last time. */
    long took;

    /** @param feature what is drawn, for profiles */
    protected Listing(String feature, int picture) {
        name = feature + ": " + NAMES[picture];
    }

    final String name() { return name; }

    /** Finds what the picture shows, and how much room that takes. On any thread. */
    public abstract void pick();

    /** Makes room for it. GL thread only. */
    public abstract void reserve(FrameList list);

    /** Writes it there. On any thread. */
    public abstract void write();
}