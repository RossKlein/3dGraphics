package Ross.Modules.space;

import Ross.Modules.tree.V;

/**
 * The sun and what goes round it, as the opening shows them: made up, and far larger beside the ways between them than the true ones, which would
 * not even be dots. Where they stand is up to {@link SpacePath}, which goes by each of them.
 */
public enum Body {
    // ---- Its map to tune: how colourful, where 1 is as it is and 0 is grey, and then how much more red, green and blue ----
    JUPITER(900,  0xD9A066, 1.25, 1.40, 1.12, 0.84),
    MARS   (450,  0xB0452C, 1.05, 2.00, 1.40, 0.85),    // the map is pink
    NEPTUNE(800,  0x4F74C8, 1.00, 1.05, 1.05, 1.00),
    SUN    (2000, 0xFFD29A, 1.00, 1.00, 1.00, 1.00),    // the map is grey: how much light comes from where
    MOON   (400,  0xA8A49E, 1.00, 1.30, 1.27, 1.24),
    EARTH  (900,  0x3E6FB0, 0.60, 1.50, 1.50, 1.50);

    /** Metres. */
    public final double radius;
    /** {@code 0xRRGGBB}, of the glow of the sun, or of the dust near a planet. */
    public final int    colour;
    public final double mapColourful;
    /** Factors for the red, green and blue of its map. */
    public final V      mapLight;

    Body(double radius, int colour, double mapColourful, double red, double green, double blue) {
        this.radius       = radius;
        this.colour       = colour;
        this.mapColourful = mapColourful;
        this.mapLight     = new V(red, green, blue);
    }

    /** Where its middle is, in metres. */
    public V place() { return SpacePath.place(this); }
}