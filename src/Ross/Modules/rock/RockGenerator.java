package Ross.Modules.rock;

import java.util.function.BooleanSupplier;

/**
 * Turns {@link RockSettings} into a mesh.
 *
 * <p>A rock is a density: metres inside the surface, negative outside. {@link RockShape} gives the big form and
 * {@link RockRelief} pushes its surface in and out for layers, blocks and cracks. The density is sampled on a grid and
 * {@link SurfaceNets} finds the surface in it. The outermost points of the grid are always outside, so every rock is
 * closed. {@link Openness} then says how enclosed each vertex is.
 *
 * <p>Takes from milliseconds to about half a second, so it belongs on a worker. Safe to call from several at once.
 */
public final class RockGenerator {

    /** Grid cells along the longest side of a rock, for each level of detail. The first is for close up. */
    public static final int[] LEVELS = {80, 40, 20, 10};

    /** The density of the outermost points of the grid, where the shape does not already say less. */
    private static final double OUTSIDE = -.01;

    /** Metres that layers and blocks have to stand out, together, for their colours to differ fully. */
    private static final double FULL_CONTRAST = .7;

    private RockGenerator() { }

    /**
     * @param resolution grid cells along the longest side
     * @param cancelled  polled now and then; once true the result is null
     */
    public static RockMesh generate(RockSettings settings, int resolution, BooleanSupplier cancelled) {
        RockShape shape = RockShape.of(settings);
        double cell = Math.max(Math.max(shape.maxX - shape.minX, shape.maxY - shape.minY), shape.maxZ - shape.minZ)
                / resolution;
        // one more cell on every side than the box needs, for the layer that is forced outside
        int nx = points(shape.maxX - shape.minX, cell) + 2;
        int ny = points(shape.maxY - shape.minY, cell) + 2;
        int nz = points(shape.maxZ - shape.minZ, cell) + 2;
        double originX = shape.minX - cell, originY = shape.minY - cell, originZ = shape.minZ - cell;
        RockRelief relief = new RockRelief(settings, Math.max(settings.crackWidth(), cell * 1.6));
        double reach = RockRelief.reach(settings);

        float[] density = new float[nx * ny * nz];
        for (int k = 0, o = 0; k < nz; k++) {
            if (cancelled.getAsBoolean()) return null;
            for (int j = 0; j < ny; j++) {
                for (int i = 0; i < nx; i++, o++) {
                    double d = density(settings, shape, relief, reach, cell,
                            originX + i * cell, originY + j * cell, originZ + k * cell);
                    boolean outermost = i == 0 || j == 0 || k == 0 || i == nx - 1 || j == ny - 1 || k == nz - 1;
                    density[o] = (float) (outermost ? Math.min(d, OUTSIDE) : d);
                }
            }
        }
        DensityGrid grid = new DensityGrid(density, nx, ny, nz, originX, originY, originZ, cell);
        return mesh(SurfaceNets.extract(grid), grid, settings, shape, relief);
    }

    /** Grid points along one side of the box. */
    private static int points(double length, double cell) {
        return Math.max(4, (int) Math.ceil(length / cell) + 1);
    }

    // ---------- density ----------

    /** Metres inside the finished rock: the shape, pushed in and out by the relief. */
    private static double density(RockSettings settings, RockShape shape, RockRelief relief, double reach, double cell,
                                  double x, double y, double z) {
        double d = shape.inside(x, y, z);
        // read before flatTopCalm() asks the shape about another point
        double shift = shape.shift();
        // relief only near the surface: elsewhere it could not change which side a point is on
        if (Math.abs(d) < reach + cell * 2) {
            d += relief.offset(x, y + shift, z) * reliefStrength(settings, shape, x, y)
                    * flatTopCalm(settings, shape, cell, x, y, z, d);
        }
        boolean wall = settings.shape() == RockSettings.Shape.CLIFF || settings.shape() == RockSettings.Shape.STACK;
        if (wall) d = Math.min(d, topCut(settings, x, y, z));
        return d;
    }

    /** The border fade of the shape; a stack also calms down towards its top. */
    private static double reliefStrength(RockSettings settings, RockShape shape, double x, double y) {
        double size = settings.size();
        double towardsTop = settings.shape() == RockSettings.Shape.STACK
                ? RockRelief.mix(.3, 1, RockRelief.smooth(0, size * .1, size - y))
                : 1;
        return shape.fade(x, y) * towardsTop;
    }

    /**
     * Less relief where the shape ends just above, to keep layers from forming caps on flat tops. A cliff has none.
     *
     * @param inside the shape at this point
     */
    private static double flatTopCalm(RockSettings settings, RockShape shape, double cell,
                                      double x, double y, double z, double inside) {
        if (settings.shape() == RockSettings.Shape.CLIFF) return 1;
        return 1 - .55 * RockRelief.smooth(.55, .95, (inside - shape.inside(x, y + cell, z)) / cell);
    }

    /** Ends a wall at its height, with an uneven rim. */
    private static double topCut(RockSettings settings, double x, double y, double z) {
        double bulgeSize = settings.bulgeSize(), blockSize = settings.blockSize();
        int seed = settings.seed();
        return settings.size() - y
                + .5 * settings.bulge() * RockRelief.noise3(x / bulgeSize, 0, z / bulgeSize, seed + 5)
                + settings.layer() * .4 * RockRelief.noise3(x / blockSize / 2, 1, z / blockSize / 2, seed + 6);
    }

    // ---------- vertices ----------

    private static RockMesh mesh(SurfaceNets.Surface surface, DensityGrid grid, RockSettings settings,
                                 RockShape shape, RockRelief relief) {
        double[] pos = surface.positions();
        int vertices = pos.length / 3;
        float[] positions = new float[pos.length];
        for (int i = 0; i < pos.length; i++) positions[i] = (float) pos[i];

        // The relief gives full contrast however little the layers and blocks stand out, which on worn rock would paint
        // bands where there are none to see
        double contrast = Math.min(1, (settings.layer() + settings.block()) / FULL_CONTRAST);
        float[] tone = new float[vertices];
        float[] crack = new float[vertices];
        for (int i = 0; i < vertices; i++) {
            double x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2];
            shape.inside(x, y, z);                    // only for the layer shift here
            relief.offset(x, y + shape.shift(), z);   // only for tone and crack here
            tone[i]  = (float) RockRelief.mix(.5, relief.tone(), contrast);
            crack[i] = (float) (relief.crack() * shape.fade(x, y) * contrast);
        }

        float[] normals = normals(pos, surface.indices());
        float[] open = Openness.of(grid, pos, normals, surface.indices(), settings.size());
        return new RockMesh(positions, normals, tone, crack, open, surface.indices(), grid.cell());
    }

    /** The mean of the normals of the triangles around each vertex, larger triangles counting for more. */
    private static float[] normals(double[] pos, int[] indices) {
        double[] sum = new double[pos.length];
        for (int t = 0; t < indices.length; t += 3) {
            int a = indices[t] * 3, b = indices[t + 1] * 3, c = indices[t + 2] * 3;
            double ux = pos[b] - pos[a], uy = pos[b + 1] - pos[a + 1], uz = pos[b + 2] - pos[a + 2];
            double vx = pos[c] - pos[a], vy = pos[c + 1] - pos[a + 1], vz = pos[c + 2] - pos[a + 2];
            // as long as twice the triangle's area, which is the weighting wanted
            double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            sum[a] += nx;  sum[a + 1] += ny;  sum[a + 2] += nz;
            sum[b] += nx;  sum[b + 1] += ny;  sum[b + 2] += nz;
            sum[c] += nx;  sum[c + 1] += ny;  sum[c + 2] += nz;
        }

        float[] normals = new float[pos.length];
        for (int i = 0; i < pos.length; i += 3) {
            double length = Math.sqrt(sum[i] * sum[i] + sum[i + 1] * sum[i + 1] + sum[i + 2] * sum[i + 2]);
            if (length == 0) {
                normals[i + 1] = 1;                   // a vertex on no triangle still needs a unit normal
                continue;
            }
            normals[i]     = (float) (sum[i] / length);
            normals[i + 1] = (float) (sum[i + 1] / length);
            normals[i + 2] = (float) (sum[i + 2] / length);
        }
        return normals;
    }
}
