package Ross.Modules.scatter;

/**
 * The things of one layer whose middles lie in one square. Never changed once made, so any thread may read it.
 *
 * <p>Laid out in flat arrays, for tens of thousands of things are looked at every frame.
 */
public interface Square {

    /** Numbers per thing in {@link #place}. */
    int PLACE = 4;

    SquareKey key();

    /** Per thing, which model it is a copy of. */
    short[] kind();

    /**
     * {@link #PLACE} numbers per thing: x and z of the model's origin from the corner of the square, with y above sea
     * level between them, then the scale.
     */
    float[] place();

    /**
     * {@link #words} per thing. The first two are its turn, from the model to the world, as a quaternion of four signed
     * normalised 16-bit numbers, x in the lowest; the rest is up to who draws it.
     */
    int[] look();

    int words();

    /** Per thing, metres from its middle that hold all of it, scaled. */
    float[] radius();

    /** Lowest and highest point of any thing, metres above sea level. */
    float minY();
    float maxY();

    default int count() { return kind().length; }
}
