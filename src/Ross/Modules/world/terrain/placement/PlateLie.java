package Ross.Modules.world.terrain.placement;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * How a plate lies on its mountain, worked out once from the finest ground: where the ground is under each part of it,
 * which way that faces, and whether the rock stands out there or is sunk. Every level of detail is bent by this one
 * answer, so that the rock keeps its shape from any distance.
 *
 * <p>It is a grid of {@link #SIDE} by {@link #SIDE} points over the plate's own plane, row by row up its y, from
 * -{@link #HALF_WIDTH}, -{@link #HALF_HEIGHT} metres of the mesh to the opposite corner. Two words to a point, read by the
 * rock vertex shader:
 * <ol start="0">
 * <li>in the low half how far out of the plane along its normal the ground is, in {@link #FURTHEST} metres, signed
 *     normalised; in the high half how much the plate stands out, 0 to 1, unsigned normalised
 * <li>x and z of the ground's unit normal, as {@link RockPacking#pair}
 * </ol>
 */
public final class PlateLie {

    public static final int SIDE = 32, WORDS = 2 * SIDE * SIDE;
    /** Metres of the unscaled mesh that the grid reaches from its middle: a little more than any plate. */
    public static final float HALF_WIDTH = 54, HALF_HEIGHT = 44;
    /** Metres that a plate is at most bent from its plane to meet the ground. */
    public static final float FURTHEST = 70;

    /** Metres between the points of the ground it is worked out from. */
    static final double GROUND = 2;

    /**
     * Degrees of slope: gentler than the first a plate is sunk, and from the second it stands out as it was made. Where
     * soil lies on the ground, and where that is bare rock.
     */
    private static final double SOIL_FROM = 44, SOIL_WHOLE = 56, ROCK_FROM = 26, ROCK_WHOLE = 35;
    /** Degrees by which the edge of the clad ground strays, and the metres over which it does. */
    private static final double RAGGED = 10, RAGGED_OVER = 64;
    /**
     * Metres to either side over which that slope is taken. Wide against the triangles of a plate, as is the above: where
     * one corner of a triangle stands out and the next is sunk, it comes out as a shard.
     */
    private static final double REACH = 22;
    /** Cosine of the angle between a plate and the ground: from the first it is sunk, from the second it is whole. */
    private static final double ASKEW = 0.5, ALONG = 0.75;
    /** Metres to either side over which the slope is taken that the rock is turned with. */
    private static final double SLOPE_REACH = 9;
    /** The most steps in looking for the ground, and metres that they may miss it by before the rock is sunk there. */
    private static final int STEPS = 12;
    private static final double CLOSE = 1, FAR_OFF = 4;
    /** Metres that the ground may be further from the plane, for each metre from one point to the next: 60 degrees. */
    private static final double MOST_SLANT = 1.7;

    private PlateLie() { }

    /**
     * Works out the lie of one plate.
     *
     * @param ground at {@link #GROUND} metres
     * @param to     where to write its {@link #WORDS}, from {@code at}
     */
    static void write(PlacedRock rock, Ground ground, long seed, int[] to, int at) {
        double[] right = Laying.rotate(rock.turn(), 1, 0, 0), up = Laying.rotate(rock.turn(), 0, 1, 0);
        double[] out = Laying.rotate(rock.turn(), 0, 0, 1);
        double acrossStep = 2 * rock.scale() * HALF_WIDTH / (SIDE - 1), upStep = 2 * rock.scale() * HALF_HEIGHT / (SIDE - 1);
        double[] far = new double[SIDE * SIDE], held = new double[SIDE * SIDE];

        // From the middle outwards, each point beginning where those before it ended. Along a ledge or over a drop the
        // normal meets the ground more than once, and neighbours that took different ones would tear the rock to blades.
        for (int j = 0; j < SIDE; j++) {
            int row = outwards(j), rowBefore = row >= SIDE / 2 ? row - 1 : row + 1;
            for (int i = 0; i < SIDE; i++) {
                int column = outwards(i), columnBefore = column >= SIDE / 2 ? column - 1 : column + 1;
                double low = -FURTHEST, high = FURTHEST, from = 0;
                if (i > 0) {
                    double beside = far[row * SIDE + columnBefore];
                    low = beside - MOST_SLANT * acrossStep;
                    high = beside + MOST_SLANT * acrossStep;
                    from = beside;
                }
                if (j > 0) {
                    double beside = far[rowBefore * SIDE + column];
                    low = Math.max(low, beside - MOST_SLANT * upStep);
                    high = Math.min(high, beside + MOST_SLANT * upStep);
                    from = i > 0 ? (from + beside) / 2 : beside;
                    if (low > high) low = high = (low + high) / 2;
                }
                low = Math.max(-FURTHEST, Math.min(FURTHEST, low));
                high = Math.max(-FURTHEST, Math.min(FURTHEST, high));

                double u = (column - (SIDE - 1) / 2.0) * acrossStep, v = (row - (SIDE - 1) / 2.0) * upStep;
                double x = rock.x() + right[0] * u + up[0] * v;
                double y = rock.y() + right[1] * u + up[1] * v;
                double z = rock.z() + right[2] * u + up[2] * v;

                // secant steps along the plate's normal; the first is exact where the ground is level
                double t0 = Math.max(low, Math.min(high, from)), f0 = over(ground, x, y, z, out, t0);
                double t = Math.max(low, Math.min(high, t0 - f0 * out[1])), missed;
                for (int n = 0; ; n++) {
                    double f = over(ground, x, y, z, out, t);
                    missed = Math.abs(f);
                    if (n == STEPS || missed < 0.05) break;
                    double rate = Math.abs(t - t0) > 0.01 ? (f - f0) / (t - t0) : 1 / Math.max(out[1], 0.25);
                    t0 = t;
                    f0 = f;
                    // where the line all but runs along the ground a step would fly off
                    t = Math.max(low, Math.min(high, t - f / Math.max(0.5, Math.min(4, rate))));
                }
                far[row * SIDE + column] = t;
                held[row * SIDE + column] = 1 - smoothstep(CLOSE, FAR_OFF, missed);
            }
        }

        for (int row = 0; row < SIDE; row++) {
            for (int column = 0; column < SIDE; column++, at += 2) {
                double u = (column - (SIDE - 1) / 2.0) * acrossStep, v = (row - (SIDE - 1) / 2.0) * upStep;
                double t = far[row * SIDE + column];
                double fx = rock.x() + right[0] * u + up[0] * v + t * out[0];
                double fz = rock.z() + right[2] * u + up[2] * v + t * out[2];

                double nx = -rise(ground, fx, fz, SLOPE_REACH, 0), nz = -rise(ground, fx, fz, 0, SLOPE_REACH);
                double length = Math.sqrt(nx * nx + 1 + nz * nz);

                double wideX = rise(ground, fx, fz, REACH, 0), wideZ = rise(ground, fx, fz, 0, REACH);
                double steep = Math.toDegrees(Math.atan(Math.hypot(wideX, wideZ)))
                        + RAGGED * (Hash.noise(seed, 142, fx, fz, RAGGED_OVER) - 0.5);
                double bare = (ground.bare(fx, fz + REACH) + ground.bare(fx + 0.866 * REACH, fz - 0.5 * REACH)
                        + ground.bare(fx - 0.866 * REACH, fz - 0.5 * REACH)) / 3;
                double along = (out[1] - out[0] * wideX - out[2] * wideZ)
                        / Math.sqrt(1 + wideX * wideX + wideZ * wideZ);
                double whole = smoothstep(SOIL_FROM + (ROCK_FROM - SOIL_FROM) * bare,
                                          SOIL_WHOLE + (ROCK_WHOLE - SOIL_WHOLE) * bare, steep)
                        * smoothstep(ASKEW, ALONG, along);
                // sunk already beside a point that found no ground, as triangles reach from one to the other
                double least = 1;
                for (int j = Math.max(0, row - 1); j <= Math.min(SIDE - 1, row + 1); j++) {
                    for (int i = Math.max(0, column - 1); i <= Math.min(SIDE - 1, column + 1); i++) {
                        least = Math.min(least, held[j * SIDE + i]);
                    }
                }
                whole *= least;

                to[at] = (int) Math.round(t / FURTHEST * 32767) & 0xFFFF | (int) Math.round(whole * 0xFFFF) << 16;
                to[at + 1] = RockPacking.pair(nx / length, nz / length);
            }
        }
    }

    /** The {@code n}-th row or column from the middle: first all of the upper half going up, then the lower going down. */
    private static int outwards(int n) { return n < SIDE / 2 ? SIDE / 2 + n : SIDE - 1 - n; }

    /** Metres that the point {@code t} along the normal from a point of the plane is above the ground. */
    private static double over(Ground ground, double x, double y, double z, double[] out, double t) {
        return y + t * out[1] - ground.height(x + t * out[0], z + t * out[2]);
    }
    /** The rise per metre between two points, one to either side. */
    private static double rise(Ground ground, double x, double z, double dx, double dz) {
        return (ground.height(x + dx, z + dz) - ground.height(x - dx, z - dz)) / (2 * (dx + dz));
    }
}