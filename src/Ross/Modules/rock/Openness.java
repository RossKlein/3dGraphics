package Ross.Modules.rock;

/**
 * How much of its surroundings each vertex sees: short walks out into the {@link DensityGrid}, in directions spread
 * over the half sphere around the normal. A walk that runs into rock is blocked, the nearer the more so.
 */
final class Openness {

    private static final int DIRECTIONS = 12;

    /** Metres walked, for a rock of the size the next constant says, and how much a hit there blocks. */
    private static final double[] DISTANCES = {.5, 1, 2, 4, 7};
    private static final double[] BLOCKING  = {1, .95, .85, .7, .5};
    private static final double   DISTANCES_FOR_SIZE = 30;

    /** Walks start this many cells off the surface, so that a coarse grid does not block them with their own face. */
    private static final double LIFT = .25;

    /** How much the ground blocks a walk that goes below it. */
    private static final double GROUND = .5;

    private Openness() { }

    /**
     * @param size of the rock, which the distances grow with
     * @return per vertex, 0 for seeing nothing to 1 for a point on a flat plain
     */
    static float[] of(DensityGrid grid, double[] positions, float[] normals, int[] indices, double size) {
        // Cosine weighted: evenly spread over a disc and then raised onto the half sphere, so all count the same
        double[] across = new double[DIRECTIONS], along = new double[DIRECTIONS], out = new double[DIRECTIONS];
        for (int i = 0; i < DIRECTIONS; i++) {
            double share = (i + .5) / DIRECTIONS, radius = Math.sqrt(share), turn = i * 2.39996;
            across[i] = radius * StrictMath.cos(turn);
            along[i]  = radius * StrictMath.sin(turn);
            out[i]    = Math.sqrt(1 - share);
        }
        double[] distances = new double[DISTANCES.length];
        for (int s = 0; s < distances.length; s++) {
            distances[s] = Math.max(DISTANCES[s] * size / DISTANCES_FOR_SIZE, grid.cell());
        }
        double lift = grid.cell() * LIFT;

        float[] open = new float[positions.length / 3];
        for (int v = 0; v < open.length; v++) {
            double nx = normals[v * 3], ny = normals[v * 3 + 1], nz = normals[v * 3 + 2];
            double x = positions[v * 3] + nx * lift;
            double y = positions[v * 3 + 1] + ny * lift;
            double z = positions[v * 3 + 2] + nz * lift;

            // two unit vectors at right angles to the normal and each other (Duff and others, 2017)
            double sign = nz >= 0 ? 1 : -1, p = -1 / (sign + nz), q = nx * ny * p;
            double tx = 1 + sign * nx * nx * p, ty = sign * q, tz = -sign * nx;
            double bx = q, by = sign + ny * ny * p, bz = -ny;

            double blocked = 0;
            for (int i = 0; i < DIRECTIONS; i++) {
                double dx = tx * across[i] + bx * along[i] + nx * out[i];
                double dy = ty * across[i] + by * along[i] + ny * out[i];
                double dz = tz * across[i] + bz * along[i] + nz * out[i];
                blocked += blocking(grid, distances, x, y, z, dx, dy, dz);
            }
            open[v] = (float) (1 - blocked / DIRECTIONS);
        }
        return smoothed(open, indices);
    }

    /** How blocked one direction is, 0 to 1. */
    private static double blocking(DensityGrid grid, double[] distances, double x, double y, double z,
                                   double dx, double dy, double dz) {
        double ground = 0;
        for (int s = 0; s < distances.length; s++) {
            double t = distances[s], py = y + dy * t;
            if (py < 0) ground = GROUND;
            if (grid.solid(x + dx * t, py, z + dz * t)) return Math.max(BLOCKING[s], ground);
        }
        return ground;
    }

    /** Each vertex averaged with its neighbours once, which takes out the speckle of so few directions. */
    private static float[] smoothed(float[] values, int[] indices) {
        float[] sum = values.clone();
        int[] count = new int[values.length];
        for (int t = 0; t < indices.length; t += 3) {
            // on a closed surface every neighbour follows its vertex in exactly one triangle
            for (int e = 0; e < 3; e++) {
                int a = indices[t + e], b = indices[t + (e + 1) % 3];
                sum[a] += values[b];
                count[a]++;
            }
        }
        for (int v = 0; v < sum.length; v++) sum[v] /= count[v] + 1;
        return sum;
    }
}
