package Ross.Modules.rock;

import java.util.Arrays;

import static Ross.Modules.rock.RockRelief.smooth;

/**
 * How broken the surface of a rock is from place to place, 0 to 1: near 0 in the middle of a large flat face, 1 where
 * the surface turns within a short way, as along a ledge, the edge of a block or a cleft.
 *
 * <p>It is measured once on the finely sampled surface and then read off for whatever mesh is made of the rock, so that
 * all levels of detail agree. One instance may be read by several threads.
 */
final class Brokenness {

    /** Metres around a point that count as near it, for a large rock, and per metre of a small one. */
    private static final double RADIUS = 1.5, RADIUS_PER_SIZE = .06;
    /** The least radius in grid cells, below which there is nothing around a point to compare it with. */
    private static final double FEWEST_CELLS = 1.3;
    /**
     * How far the normals around a point have to differ, as what their mean lacks of length 1, to count as broken at all
     * and to count as fully broken. The first is above the ripple that the grid leaves on a slanting face.
     */
    private static final double FLAT = .02, BROKEN = .13;
    /** The least value of a fully rounded rock, which is weathered all over. */
    private static final double WEATHERED = .3;

    /** Where in a triangle a corner reads from: these shares of the way to the other two corners. */
    private static final double[][] SAMPLES = {{0, 0}, {.5, -.2}, {-.2, .5}};

    private final double radius;
    private final double floor;
    /** The finely sampled surface, x, y, z per point, sorted into cubes as wide as the radius. */
    private final double[] points;
    private final double[] values;
    private final double   minX, minY, minZ;
    private final int      nx, ny, nz;
    /** Where the points of each cube start; one more than there are cubes. */
    private final int[]    start;

    /**
     * @param surface the sampled surface, before any simplifying
     * @param cell    metres between the points it was made from
     */
    Brokenness(SurfaceNets.Surface surface, RockSettings settings, double cell) {
        double[] pos = surface.positions();
        float[] normals = RockGenerator.normals(pos, surface.indices());
        radius = Math.max(cell * FEWEST_CELLS, Math.min(RADIUS, settings.size() * RADIUS_PER_SIZE));
        floor = WEATHERED * smooth(.1, .35, settings.body().round());

        double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE,
                        -Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (int i = 0; i < pos.length; i++) {
            box[i % 3]     = Math.min(box[i % 3], pos[i]);
            box[i % 3 + 3] = Math.max(box[i % 3 + 3], pos[i]);
        }
        minX = box[0];
        minY = box[1];
        minZ = box[2];
        nx = (int) ((box[3] - minX) / radius) + 1;
        ny = (int) ((box[4] - minY) / radius) + 1;
        nz = (int) ((box[5] - minZ) / radius) + 1;

        int count = pos.length / 3;
        int[] cube = new int[count];
        start = new int[nx * ny * nz + 1];
        for (int i = 0; i < count; i++) {
            cube[i] = (int) ((pos[i * 3] - minX) / radius)
                    + nx * ((int) ((pos[i * 3 + 1] - minY) / radius) + ny * (int) ((pos[i * 3 + 2] - minZ) / radius));
            start[cube[i] + 1]++;
        }
        for (int c = 1; c < start.length; c++) start[c] += start[c - 1];
        points = new double[pos.length];
        double[] sorted = new double[pos.length];
        int[] filled = new int[start.length - 1];
        for (int i = 0; i < count; i++) {
            int to = start[cube[i]] + filled[cube[i]]++;
            System.arraycopy(pos, i * 3, points, to * 3, 3);
            for (int d = 0; d < 3; d++) sorted[to * 3 + d] = normals[i * 3 + d];
        }

        values = new double[count];
        double[] sum = new double[4];
        for (int i = 0; i < count; i++) {
            gather(points[i * 3], points[i * 3 + 1], points[i * 3 + 2], radius, sorted, 3, sum);
            double length = Math.sqrt(sum[0] * sum[0] + sum[1] * sum[1] + sum[2] * sum[2]) / sum[3];
            values[i] = smooth(FLAT, BROKEN, 1 - length);
        }
    }

    /**
     * Adds into {@code sum} the given numbers of all points within reach, nearer ones counting for more, and after them
     * the total weight.
     */
    private void gather(double x, double y, double z, double reach, double[] of, int width, double[] sum) {
        Arrays.fill(sum, 0);
        int i0 = cube(x - reach - minX, nx), i1 = cube(x + reach - minX, nx);
        int j0 = cube(y - reach - minY, ny), j1 = cube(y + reach - minY, ny);
        int k0 = cube(z - reach - minZ, nz), k1 = cube(z + reach - minZ, nz);
        for (int k = k0; k <= k1; k++) {
            for (int j = j0; j <= j1; j++) {
                int row = nx * (j + ny * k);
                for (int p = start[row + i0]; p < start[row + i1 + 1]; p++) {
                    double a = points[p * 3] - x, b = points[p * 3 + 1] - y, c = points[p * 3 + 2] - z;
                    double weight = 1 - (a * a + b * b + c * c) / (reach * reach);
                    if (weight <= 0) continue;
                    for (int d = 0; d < width; d++) sum[d] += weight * of[p * width + d];
                    sum[width] += weight;
                }
            }
        }
    }

    private int cube(double from, int count) {
        return Math.max(0, Math.min(count - 1, (int) Math.floor(from / radius)));
    }

    /** At a point near the surface. A simplified mesh strays from it, so the reach widens until something is found. */
    private double at(double x, double y, double z, double[] sum) {
        for (double reach = radius; reach <= radius * 8; reach *= 2) {
            gather(x, y, z, reach, values, 1, sum);
            if (sum[1] > 0) return sum[0] / sum[1];
        }
        return 0;
    }

    /**
     * Per vertex of a mesh of this rock, in the space of the sampled surface. Each vertex reads from a little way into
     * each of its triangles rather than at itself: a corner of a large flat face then stays calm although it lies on an
     * edge, and no single vertex stands out.
     */
    float[] of(float[] positions, int[] indices) {
        double[] total = new double[positions.length / 3], weights = new double[positions.length / 3];
        double[] sum = new double[2], corner = new double[3], side = new double[6];
        for (int t = 0; t < indices.length; t += 3) {
            double area = area(positions, indices[t] * 3, indices[t + 1] * 3, indices[t + 2] * 3);
            double weight = Math.sqrt(area) + 1e-9;
            for (int e = 0; e < 3; e++) {
                int v = indices[t + e];
                for (int d = 0; d < 3; d++) {
                    corner[d] = positions[v * 3 + d];
                    side[d]     = positions[indices[t + (e + 1) % 3] * 3 + d] - corner[d];
                    side[3 + d] = positions[indices[t + (e + 2) % 3] * 3 + d] - corner[d];
                }
                // towards the middle of the triangle, but no farther than the radius reaches
                double x = (side[0] + side[3]) / 3, y = (side[1] + side[4]) / 3, z = (side[2] + side[5]) / 3;
                double far = Math.sqrt(x * x + y * y + z * z);
                double in = far > radius ? radius / far : 1;
                double value = 0;
                for (double[] sample : SAMPLES) {
                    value += at(corner[0] + in * (x + sample[0] * side[0] + sample[1] * side[3]),
                                corner[1] + in * (y + sample[0] * side[1] + sample[1] * side[4]),
                                corner[2] + in * (z + sample[0] * side[2] + sample[1] * side[5]), sum);
                }
                total[v]   += weight * value / SAMPLES.length;
                weights[v] += weight;
            }
        }
        float[] broken = new float[total.length];
        for (int v = 0; v < broken.length; v++) {
            double value = weights[v] > 0 ? total[v] / weights[v] : 0;
            broken[v] = (float) Math.min(1, floor + (1 - floor) * value);
        }
        return broken;
    }

    /** Twice the area of the triangle whose corners start at these places. */
    private static double area(float[] p, int a, int b, int c) {
        double ux = p[b] - p[a], uy = p[b + 1] - p[a + 1], uz = p[b + 2] - p[a + 2];
        double vx = p[c] - p[a], vy = p[c + 1] - p[a + 1], vz = p[c + 2] - p[a + 2];
        double x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        return Math.sqrt(x * x + y * y + z * z);
    }
}
