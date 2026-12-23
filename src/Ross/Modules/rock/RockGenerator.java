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

    /** The density of the outermost points of the grid, where the shape does not already say less. */
    private static final double OUTSIDE = -.01;

    /** Metres that layers and blocks have to stand out, together, for their colours to differ fully. */
    private static final double FULL_CONTRAST = .7;

    private RockGenerator() { }

    /** Grid cells along the longest side for each cell of radius of what is taken off as too thin. */
    private static final int THIN = 64;

    /** From this many grid cells along the longest side, broken rock keeps its edges as the grid finds them. */
    static final int SHARP = 56;

    /** Points along each side of a block that may be passed over at once. */
    private static final int BLOCK = 4;

    /**
     * The surface of a rock before it has been coloured, and what colouring it takes. One instance serves one thread.
     */
    record Sampled(DensityGrid grid, SurfaceNets.Surface surface, RockSettings settings, RockShape shape,
                   RockRelief relief) {

        /** The mesh of the given surface of this rock, with normals, colours and openness. */
        RockMesh mesh(double[] positions, int[] indices) {
            return RockGenerator.mesh(positions, indices, this);
        }
    }

    /**
     * @param resolution grid cells along the longest side
     * @param cancelled  polled now and then; once true the result is null
     */
    public static RockMesh generate(RockSettings settings, int resolution, BooleanSupplier cancelled) {
        Sampled rock = sample(settings, resolution, false, cancelled);
        return rock == null ? null : rock.mesh(rock.surface().positions(), rock.surface().indices());
    }

    /**
     * As {@link #generate}, up to the surface.
     *
     * @param coarse for the far levels of detail, see {@link RockRelief}
     */
    static Sampled sample(RockSettings settings, int resolution, boolean coarse, BooleanSupplier cancelled) {
        RockShape shape = RockShape.of(settings);
        double cell = Math.max(Math.max(shape.maxX - shape.minX, shape.maxY - shape.minY), shape.maxZ - shape.minZ)
                / resolution;
        // one more cell on every side than the box needs, for the layer that is forced outside
        int nx = points(shape.maxX - shape.minX, cell) + 2;
        int ny = points(shape.maxY - shape.minY, cell) + 2;
        int nz = points(shape.maxZ - shape.minZ, cell) + 2;
        double originX = shape.minX - cell, originY = shape.minY - cell, originZ = shape.minZ - cell;
        boolean jointed = settings.relief().jointed();
        // a crack thinner than a cell would come and go; broken rock keeps them as narrow as the grid can hold
        // on the fine grid of a large rock, a joint much thinner than this comes out as a row of teeth
        double thinnest = cell * (jointed ? 1.3 : 1.6);
        RockRelief relief = new RockRelief(settings, Math.max(settings.relief().crackWidth(), thinnest),
                coarse);
        double reach = RockRelief.reach(settings);

        float[] density = new float[nx * ny * nz];
        // farther than this from the shape the relief cannot change which side a point is on, nor its neighbours'
        double far = reach + cell * 2 + cell * BLOCK * .87 * 1.1;
        boolean wall = settings.shape() == RockSettings.Shape.CLIFF || settings.shape() == RockSettings.Shape.STACK;
        for (int k0 = 0; k0 < nz; k0 += BLOCK) {
            if (cancelled.getAsBoolean()) return null;
            for (int j0 = 0; j0 < ny; j0 += BLOCK) {
                for (int i0 = 0; i0 < nx; i0 += BLOCK) {
                    double middle = shape.inside(originX + (i0 + 1.5) * cell, originY + (j0 + 1.5) * cell,
                            originZ + (k0 + 1.5) * cell);
                    // the top of a wall is cut after the shape, so being deep inside the shape says nothing there
                    boolean passed = middle < -far || middle > far && !wall;
                    for (int k = k0; k < Math.min(k0 + BLOCK, nz); k++) {
                        for (int j = j0; j < Math.min(j0 + BLOCK, ny); j++) {
                            for (int i = i0; i < Math.min(i0 + BLOCK, nx); i++) {
                                double d = passed ? middle : density(settings, shape, relief, reach, cell,
                                        originX + i * cell, originY + j * cell, originZ + k * cell);
                                boolean outermost = i == 0 || j == 0 || k == 0
                                        || i == nx - 1 || j == ny - 1 || k == nz - 1;
                                density[i + nx * (j + ny * k)] = (float) (outermost ? Math.min(d, OUTSIDE) : d);
                            }
                        }
                    }
                }
            }
        }
        // the jumps of broken rock leave slivers and pinholes a cell wide, which no simplifying can take out again
        if (jointed) {
            // on a coarse grid even one cell of radius is a large share of the rock, and would eat most of it
            if (!coarse) open(density, nx, ny, nz, resolution / THIN);
            // averaging rounds every edge, so only the small and coarse grids, which need it, get it
            if (coarse || resolution < SHARP) soften(density, nx, ny, nz);
        }
        DensityGrid grid = new DensityGrid(density, nx, ny, nz, originX, originY, originZ, cell);
        return new Sampled(grid, SurfaceNets.extract(grid, !jointed), settings, shape, relief);
    }

    /**
     * Takes off whatever is thinner than twice the radius and a cell, such as needles and flakes: every point gets the
     * least density around it, and then the most of those. Flat faces and clefts stay as they were. A radius of 0
     * leaves everything.
     */
    private static void open(float[] density, int nx, int ny, int nz, int radius) {
        extreme(density, nx, ny, nz, radius, -1);
        extreme(density, nx, ny, nz, radius, 1);
    }

    /** The largest (sign 1) or smallest (sign -1) density within the radius, along x, then y, then z. */
    private static void extreme(float[] density, int nx, int ny, int nz, int radius, int sign) {
        int[] counts = {nx, ny, nz};
        float[] line = new float[Math.max(nx, Math.max(ny, nz))];
        for (int axis = 0, stride = 1; axis < 3; stride *= counts[axis], axis++) {
            int length = counts[axis];
            for (int start = 0; start < density.length; start++) {
                // the first point of a line along this axis
                if (start / stride % length != 0) continue;
                for (int i = 0; i < length; i++) line[i] = density[start + i * stride] * sign;
                for (int i = 0; i < length; i++) {
                    float best = line[i];
                    for (int j = Math.max(0, i - radius); j <= Math.min(length - 1, i + radius); j++) {
                        if (line[j] > best) best = line[j];
                    }
                    density[start + i * stride] = best * sign;
                }
            }
        }
    }

    /** Averages each inner point with its two neighbours, along x, then y, then z. */
    private static void soften(float[] density, int nx, int ny, int nz) {
        int[] counts = {nx, ny, nz};
        float[] line = new float[Math.max(nx, Math.max(ny, nz))];
        for (int axis = 0, stride = 1; axis < 3; stride *= counts[axis], axis++) {
            int length = counts[axis];
            for (int start = 0; start < density.length; start++) {
                // the first point of a line along this axis
                if (start / stride % length != 0) continue;
                for (int i = 0; i < length; i++) line[i] = density[start + i * stride];
                for (int i = 1; i < length - 1; i++) {
                    density[start + i * stride] = .09f * line[i - 1] + .82f * line[i] + .09f * line[i + 1];
                }
            }
        }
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
                ? RockRelief.mix(settings.relief().jointed() ? .7 : .3, 1, RockRelief.smooth(0, size * .1, size - y))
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
        // broken rock keeps its ledges right up to the top
        if (settings.shape() == RockSettings.Shape.CLIFF || settings.relief().jointed()) return 1;
        return 1 - .55 * RockRelief.smooth(.55, .95, (inside - shape.inside(x, y + cell, z)) / cell);
    }

    /** Ends a wall at its height, with an uneven rim. */
    private static double topCut(RockSettings settings, double x, double y, double z) {
        RockSettings.Relief r = settings.relief();
        double bulgeSize = r.bulgeSize(), blockSize = r.blockSize();
        int seed = settings.seed();
        return settings.size() - y
                + .5 * r.bulge() * RockRelief.noise3(x / bulgeSize, 0, z / bulgeSize, seed + 5)
                + r.layer() * .4 * RockRelief.noise3(x / blockSize / 2, 1, z / blockSize / 2, seed + 6);
    }

    // ---------- vertices ----------

    private static RockMesh mesh(double[] pos, int[] indices, Sampled rock) {
        DensityGrid grid = rock.grid();
        RockSettings settings = rock.settings();
        RockShape shape = rock.shape();
        RockRelief relief = rock.relief();
        int vertices = pos.length / 3;
        float[] positions = new float[pos.length];
        for (int i = 0; i < pos.length; i++) positions[i] = (float) pos[i];

        // The relief gives full contrast however little the layers and blocks stand out, which on worn rock would paint
        // bands where there are none to see
        RockSettings.Relief r = settings.relief();
        double contrast = Math.min(1, (r.layer() + r.block()) / (FULL_CONTRAST * r.scale()));
        float[] tone = new float[vertices];
        float[] crack = new float[vertices];
        for (int i = 0; i < vertices; i++) {
            double x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2];
            shape.inside(x, y, z);                    // only for the layer shift here
            relief.offset(x, y + shape.shift(), z);   // only for tone and crack here
            tone[i]  = (float) RockRelief.mix(.5, relief.tone(), contrast);
            crack[i] = (float) (relief.crack() * shape.fade(x, y) * contrast);
        }

        float[] normals = normals(pos, indices);
        float[] open = Openness.of(grid, pos, normals, indices, settings.size());
        return new RockMesh(positions, normals, tone, crack, open, indices, grid.cell());
    }

    /** The mean of the normals of the triangles around each vertex, larger triangles counting for more. */
    static float[] normals(double[] pos, int[] indices) {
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
