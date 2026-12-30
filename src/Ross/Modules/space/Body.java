package Ross.Modules.space;

import Ross.Modules.tree.V;

/**
 * The sun and what goes round it, as the opening shows them: made up, and far larger beside the ways between them than the true ones, which would
 * not even be dots. Where they stand is up to {@link SpacePath}, which goes by each of them.
 */
public enum Body {
    JUPITER(900,  0xD9A066),
    MARS   (450,  0xB0452C),
    NEPTUNE(800,  0x4F74C8),
    SUN    (2000, 0xFFF1DC),
    MOON   (400,  0xA8A49E),
    EARTH  (900,  0x3E6FB0);

    /** Metres. */
    public final double radius;
    /** {@code 0xRRGGBB}. */
    public final int    colour;

    Body(double radius, int colour) {
        this.radius = radius;
        this.colour = colour;
    }

    /** Where its middle is, in metres. */
    public V place() { return SpacePath.place(this); }
}