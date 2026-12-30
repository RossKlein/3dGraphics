package Ross.Modules.rock;

import java.util.function.BooleanSupplier;

/**
 * Makes meshes of any solid that can say how far inside it a point lies, by the steps that rocks are made with: sampled on
 * a grid, the surface found by {@link SurfaceNets}, and brought down to a number of triangles by {@link MeshSimplifier}.
 */
public final class SolidMesher {

    /** Points along each side of a block that is passed over at once where the surface is far. */
    private static final int BLOCK = 4;
    private static final float OUTSIDE = -.01f;

    private SolidMesher() { }

    public interface Solid {
        /** About how far inside the solid a point is, less than 0 outside. It must not change by more than 1 per unit. */
        double inside(double x, double y, double z);
    }

    /**
     * @param box        the least x, y and z, then the largest
     * @param resolution cells of the grid along its longest side
     * @param triangles  the most of each level of detail, finest first
     * @return the levels, whose {@link RockMesh#broken} is 0 and whose normals are the means of the faces around; null if cancelled
     */
    public static RockMesh[] make(Solid solid, double[] box, int resolution, int[] triangles, BooleanSupplier cancelled) {
        double cell = Math.max(box[3] - box[0], Math.max(box[4] - box[1], box[5] - box[2])) / resolution;
        int nx = points(box[3] - box[0], cell), ny = points(box[4] - box[1], cell), nz = points(box[5] - box[2], cell);
        double x0 = box[0] - cell, y0 = box[1] - cell, z0 = box[2] - cell, far = cell * BLOCK * 1.25;
        float[] density = new float[nx * ny * nz];
        for (int k0 = 0; k0 < nz; k0 += BLOCK) {
            if (cancelled.getAsBoolean()) return null;
            for (int j0 = 0; j0 < ny; j0 += BLOCK) {
                for (int i0 = 0; i0 < nx; i0 += BLOCK) {
                    double middle = solid.inside(x0 + (i0 + 1.5) * cell, y0 + (j0 + 1.5) * cell, z0 + (k0 + 1.5) * cell);
                    boolean passed = Math.abs(middle) > far;
                    for (int k = k0; k < Math.min(k0 + BLOCK, nz); k++) {
                        for (int j = j0; j < Math.min(j0 + BLOCK, ny); j++) {
                            for (int i = i0; i < Math.min(i0 + BLOCK, nx); i++) {
                                float d = (float) (passed ? middle : solid.inside(x0 + i * cell, y0 + j * cell, z0 + k * cell));
                                boolean outermost = i == 0 || j == 0 || k == 0 || i == nx - 1 || j == ny - 1 || k == nz - 1;
                                density[i + nx * (j + ny * k)] = outermost ? Math.min(d, OUTSIDE) : d;
                            }
                        }
                    }
                }
            }
        }
        SurfaceNets.Surface surface = SurfaceNets.extract(new DensityGrid(density, nx, ny, nz, x0, y0, z0, cell), true);
        double[] from = surface.positions();
        float[] positions = new float[from.length];
        for (int i = 0; i < from.length; i++) positions[i] = (float) from[i];
        MeshSimplifier simplifier = new MeshSimplifier(new RockMesh(positions, new float[from.length], new float[from.length / 3],
                surface.indices(), cell));
        RockMesh[] levels = new RockMesh[triangles.length];
        for (int level = 0; level < levels.length; level++) {
            if (cancelled.getAsBoolean()) return null;
            simplifier.reduceTo(triangles[level]);
            RockMesh mesh = simplifier.mesh(0);
            double[] exact = new double[mesh.positions().length];
            for (int i = 0; i < exact.length; i++) exact[i] = mesh.positions()[i];
            levels[level] = new RockMesh(mesh.positions(), RockGenerator.normals(exact, mesh.indices()), new float[mesh.vertices()],
                    mesh.indices(), cell);
        }
        return levels;
    }

    /** With one more on every side than the box needs, for the layer that is forced outside. */
    private static int points(double length, double cell) { return Math.max(4, (int) Math.ceil(length / cell) + 1) + 2; }
}
