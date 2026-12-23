package Ross.Modules.rock;

import java.util.Arrays;

/**
 * Finds the surface in a grid of densities, positive being solid: one vertex per cell the surface passes through, and
 * two triangles per grid edge it crosses. Then evens out the ripples the grid leaves and drops loose chips.
 */
final class SurfaceNets {

    /**
     * @param positions x, y, z per vertex, still in double so that colouring samples exactly where the vertex is
     * @param indices   three per triangle, anticlockwise seen from outside
     */
    record Surface(double[] positions, int[] indices) { }

    /** The two corners of each of the twelve edges of a cell. Bit 0 of a corner is x, bit 1 y, bit 2 z. */
    private static final int[] EDGES =
            {0, 1, 2, 3, 4, 5, 6, 7, 0, 2, 1, 3, 4, 6, 5, 7, 0, 4, 1, 5, 2, 6, 3, 7};

    private SurfaceNets() { }

    /**
     * @param grid   with every outermost point outside, which makes the surface closed
     * @param smooth evens out the ripples of the grid, which also rounds off edges
     */
    static Surface extract(DensityGrid grid, boolean smooth) {
        int[] vertexOfCell = new int[grid.density().length];
        Doubles positions = vertices(grid, vertexOfCell);
        Ints indices = triangles(grid, vertexOfCell);

        double[] pos = positions.toArray();
        int[] idx = indices.toArray();
        if (smooth) {
            // one pass inward and a slightly stronger one outward, so the rock does not shrink
            smooth(pos, idx, .5);
            smooth(pos, idx, -.52);
        }
        return withoutChips(pos, idx);
    }

    // ---------- surface ----------

    /** One vertex per mixed cell, at the mean of the points where the surface crosses the cell's edges. */
    private static Doubles vertices(DensityGrid grid, int[] vertexOfCell) {
        float[] density = grid.density();
        int nx = grid.nx(), ny = grid.ny(), nz = grid.nz();
        double cell = grid.cell();
        Arrays.fill(vertexOfCell, -1);
        Doubles positions = new Doubles();
        int sy = nx, sz = nx * ny;
        int[] corners = {0, 1, sy, sy + 1, sz, sz + 1, sz + sy, sz + sy + 1};

        for (int k = 0; k < nz - 1; k++) {
            for (int j = 0; j < ny - 1; j++) {
                for (int i = 0; i < nx - 1; i++) {
                    int o = i + j * sy + k * sz, mask = 0;
                    for (int c = 0; c < 8; c++) if (density[o + corners[c]] > 0) mask |= 1 << c;
                    if (mask == 0 || mask == 255) continue;

                    double x = 0, y = 0, z = 0;
                    int crossings = 0;
                    for (int e = 0; e < EDGES.length; e += 2) {
                        int a = EDGES[e], b = EDGES[e + 1];
                        if ((mask >> a & 1) == (mask >> b & 1)) continue;
                        double va = density[o + corners[a]], vb = density[o + corners[b]], t = va / (va - vb);
                        crossings++;
                        x += RockRelief.mix(a & 1, b & 1, t);
                        y += RockRelief.mix(a >> 1 & 1, b >> 1 & 1, t);
                        z += RockRelief.mix(a >> 2, b >> 2, t);
                    }
                    vertexOfCell[o] = positions.size / 3;
                    positions.add(grid.originX() + (i + x / crossings) * cell);
                    positions.add(grid.originY() + (j + y / crossings) * cell);
                    positions.add(grid.originZ() + (k + z / crossings) * cell);
                }
            }
        }
        return positions;
    }

    /** A quad across every grid edge with solid at one end only, joining the four cells around that edge. */
    private static Ints triangles(DensityGrid grid, int[] vertexOfCell) {
        float[] density = grid.density();
        int nx = grid.nx(), ny = grid.ny(), nz = grid.nz();
        Ints indices = new Ints();
        int sx = 1, sy = nx, sz = nx * ny;
        int[] id = vertexOfCell;

        // from 0, as an edge may run inward from the outermost layer. No edge within that layer is crossed, so the four
        // cells around a crossed edge all exist
        for (int k = 0; k < nz - 1; k++) {
            for (int j = 0; j < ny - 1; j++) {
                for (int i = 0; i < nx - 1; i++) {
                    int o = i + j * sy + k * sz;
                    boolean solid = density[o] > 0;
                    if (solid != density[o + sx] > 0) {
                        quad(indices, id[o - sy - sz], id[o - sz], id[o], id[o - sy], solid);
                    }
                    if (solid != density[o + sy] > 0) {
                        quad(indices, id[o - sx - sz], id[o - sx], id[o], id[o - sz], solid);
                    }
                    if (solid != density[o + sz] > 0) {
                        quad(indices, id[o - sx - sy], id[o - sy], id[o], id[o - sx], solid);
                    }
                }
            }
        }
        return indices;
    }

    private static void quad(Ints indices, int a, int b, int c, int d, boolean forward) {
        if (a < 0 || b < 0 || c < 0 || d < 0) return;
        if (forward) {
            indices.add(a, b, c);
            indices.add(a, c, d);
        } else {
            indices.add(a, c, b);
            indices.add(a, d, c);
        }
    }

    // ---------- clean up ----------

    /** Moves each well connected vertex part of the way to the mean of its neighbours, or away for a negative part. */
    private static void smooth(double[] pos, int[] idx, double part) {
        int n = pos.length / 3;
        float[] sum = new float[n * 3];
        int[] count = new int[n];
        for (int t = 0; t < idx.length; t += 3) {
            for (int e = 0; e < 3; e++) {
                int p = idx[t + e], q = idx[t + (e + 1) % 3];
                for (int d = 0; d < 3; d++) {
                    sum[p * 3 + d] += pos[q * 3 + d];
                    sum[q * 3 + d] += pos[p * 3 + d];
                }
                count[p]++;
                count[q]++;
            }
        }
        for (int i = 0; i < n; i++) {
            if (count[i] <= 7) continue;
            for (int d = 0; d < 3; d++) pos[i * 3 + d] += part * ((double) sum[i * 3 + d] / count[i] - pos[i * 3 + d]);
        }
    }

    /** Keeps only pieces of real size next to the largest, so that no chips float in the air. */
    private static Surface withoutChips(double[] pos, int[] idx) {
        int n = pos.length / 3;
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;
        for (int i = 0; i < idx.length; i += 3) {
            int a = find(parent, idx[i]);
            parent[find(parent, idx[i + 1])] = a;
            parent[find(parent, idx[i + 2])] = a;
        }

        int[] size = new int[n];
        int largest = 0;
        for (int i = 0; i < n; i++) largest = Math.max(largest, ++size[find(parent, i)]);

        int[] map = new int[n];
        double[] kept = new double[pos.length];
        int vertices = 0;
        for (int i = 0; i < n; i++) {
            if (size[find(parent, i)] > largest * .04) {
                System.arraycopy(pos, i * 3, kept, vertices * 3, 3);
                map[i] = vertices++;
            } else {
                map[i] = -1;
            }
        }

        int[] keptIndices = new int[idx.length];
        int indices = 0;
        for (int i : idx) if (map[i] >= 0) keptIndices[indices++] = map[i];
        return new Surface(Arrays.copyOf(kept, vertices * 3), Arrays.copyOf(keptIndices, indices));
    }

    private static int find(int[] parent, int a) {
        while (parent[a] != a) {
            parent[a] = parent[parent[a]];
            a = parent[a];
        }
        return a;
    }

    // ---------- growable arrays ----------

    private static final class Doubles {
        double[] values = new double[3 * 1024];
        int size;

        void add(double value) {
            if (size == values.length) values = Arrays.copyOf(values, size * 2);
            values[size++] = value;
        }

        double[] toArray() {
            return Arrays.copyOf(values, size);
        }
    }

    private static final class Ints {
        int[] values = new int[6 * 1024];
        int size;

        void add(int a, int b, int c) {
            if (size + 3 > values.length) values = Arrays.copyOf(values, values.length * 2);
            values[size++] = a;
            values[size++] = b;
            values[size++] = c;
        }

        int[] toArray() {
            return Arrays.copyOf(values, size);
        }
    }
}
