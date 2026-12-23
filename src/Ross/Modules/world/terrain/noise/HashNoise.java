package Ross.Modules.world.terrain.noise;

/**
 * 2D simplex noise whose directions come from a hash instead of a table, so it never repeats and works at any
 * distance from the origin.
 *
 * <p>{@code at(layer, x, z)} is the {@code n(L)} of the terrain spec: simplex noise at {@code (x / L, z / L)}. The
 * terrain rules compare it with fixed limits, so its spread matters: range about -1 to 1, standard deviation 0.537.
 */
public final class HashNoise {

    /** Skew from the square lattice to the triangular one, (sqrt(3) - 1) / 2, and back, (3 - sqrt(3)) / 6. */
    private static final double SKEW = (Math.sqrt(3) - 1) / 2;
    private static final double UNSKEW = (3 - Math.sqrt(3)) / 6;

    /** Brings the sum of the corners to the wanted spread: measured, this gives a standard deviation of 0.537. */
    private static final double SCALE = 98.83;

    /** Unit vectors every 22.5 degrees. Strict maths, so that every machine builds the same world. */
    private static final double[] DIRECTION_X = new double[16];
    private static final double[] DIRECTION_Z = new double[16];

    static {
        for (int i = 0; i < DIRECTION_X.length; i++) {
            DIRECTION_X[i] = StrictMath.cos(i * Math.PI / 8);
            DIRECTION_Z[i] = StrictMath.sin(i * Math.PI / 8);
        }
    }

    /** One per {@link NoiseLayer}, by ordinal, so that the layers are independent. */
    private final long[] seeds = new long[NoiseLayer.values().length];

    public HashNoise(long seed) {
        for (int layer = 0; layer < seeds.length; layer++) {
            long h = seed + (layer + 1) * 0x9E3779B97F4A7C15L;
            h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
            h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
            seeds[layer] = h ^ (h >>> 31);
        }
    }

    /**
     * @param x world position in metres
     * @param z world position in metres
     */
    public double at(NoiseLayer layer, double x, double z) {
        return at(seeds[layer.ordinal()], x / layer.size, z / layer.size);
    }

    /** The same noise for any well-mixed seed, at a position already divided by the size of its features. */
    public static double at(long seed, double u, double v) {
        // The lattice cell; a cast rounds towards zero, which is one too high below it
        double skew = (u + v) * SKEW;
        double su = u + skew;
        double sv = v + skew;
        long i = (long) su;
        long j = (long) sv;
        if (su < i) i--;
        if (sv < j) j--;

        // Offsets from the three corners of the triangle the point is in
        double unskew = (i + j) * UNSKEW;
        double x0 = u - (i - unskew);
        double z0 = v - (j - unskew);
        int i1 = x0 > z0 ? 1 : 0;
        int j1 = 1 - i1;

        return SCALE * (corner(seed, i, j, x0, z0)
                + corner(seed, i + i1, j + j1, x0 - i1 + UNSKEW, z0 - j1 + UNSKEW)
                + corner(seed, i + 1, j + 1, x0 - 1 + 2 * UNSKEW, z0 - 1 + 2 * UNSKEW));
    }

    private static double corner(long seed, long i, long j, double dx, double dz) {
        double falloff = 0.5 - dx * dx - dz * dz;
        // Clamped rather than returning early: whether a corner reaches the point is too random to branch on well
        falloff = Math.max(falloff, 0);

        long h = seed ^ (i * 0x9E3779B97F4A7C15L) ^ (j * 0xC2B2AE3D27D4EB4FL);
        h = (h ^ (h >>> 32)) * 0xD6E8FEB86659FD93L;
        h = (h ^ (h >>> 32)) * 0xD6E8FEB86659FD93L;
        int direction = (int) (h >>> 60);

        falloff *= falloff;
        return falloff * falloff * (DIRECTION_X[direction] * dx + DIRECTION_Z[direction] * dz);
    }
}
