package Ross.Modules.rock;

import java.util.Arrays;

/**
 * Decides where the edges of a mesh are lit as edges, once for the whole mesh: its triangles are split into patches of
 * nearly one direction, and the border between two patches is sharp only where they are turned far from each other, as
 * at the edge of a block or ledge. A vertex on a sharp border is repeated, with the normal of each side. Everywhere else
 * the light runs smoothly across, as a face that is only gently bent has no edge in it.
 *
 * <p>Sharpness goes by whole patches: deciding at each vertex by itself would leave an edge sharp at one end and smooth
 * at the other, which shows as a wedge of light across a triangle.
 */
final class Creasing {

    /**
     * How far a triangle may be turned from the mean of the patch it grows into, and how far two patches have to be
     * turned from each other for their border to be sharp, in degrees: for broken rock and for rounded.
     */
    private static final double GROW = 20, ROUNDED_GROW = 35;
    private static final double SHARP = 35, ROUNDED_SHARP = 40;
    /** A patch cannot grow round a bend: no triangle of it is turned farther than this from the first, per GROW. */
    private static final double SEED_PLAY = 1.7;

    /** A patch of less than this share of the area of the one beside it is a bevel or sliver and joins it. */
    private static final double SMALL_SHARE = .15;
    /** So does one of one or two triangles, unless it is at least this share of the whole surface. */
    private static final double LARGE = 1.0 / 300;
    /** But not where it is turned farther than this from all that lie beside it, in degrees. */
    private static final double APART = 45;
    /** Rounds in which borders are straightened. */
    private static final int ROUNDS = 4;
    /** A triangle may go over to the patch beside it if it is turned no farther than this from it, in degrees. */
    private static final double BORDER_PLAY = 30;

    private final int      triangles;
    private final int[]    indices;
    /** Per triangle: unit normal, area, and the triangle across each of its three edges or -1. */
    private final double[] unit, area;
    private final int[]    across;
    private final double[] length;

    /** Per triangle. */
    private final int[]    patch;
    /** Per patch: the normals of its triangles, each as long as its area, added up; its area; how many they are. */
    private final double[] sum, size;
    private final int[]    members;
    private int            patches;

    private Creasing(RockMesh mesh) {
        indices = mesh.indices();
        triangles = mesh.triangles();
        unit = new double[triangles * 3];
        area = new double[triangles];
        length = new double[triangles * 3];
        float[] pos = mesh.positions();
        for (int t = 0; t < triangles; t++) {
            int a = indices[t * 3] * 3, b = indices[t * 3 + 1] * 3, c = indices[t * 3 + 2] * 3;
            double ux = pos[b] - pos[a], uy = pos[b + 1] - pos[a + 1], uz = pos[b + 2] - pos[a + 2];
            double vx = pos[c] - pos[a], vy = pos[c + 1] - pos[a + 1], vz = pos[c + 2] - pos[a + 2];
            double x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
            double twice = Math.sqrt(x * x + y * y + z * z);
            area[t] = twice / 2;
            if (twice > 0) {
                unit[t * 3]     = x / twice;
                unit[t * 3 + 1] = y / twice;
                unit[t * 3 + 2] = z / twice;
            }
            for (int e = 0; e < 3; e++) {
                int p = indices[t * 3 + e] * 3, q = indices[t * 3 + (e + 1) % 3] * 3;
                double dx = pos[p] - pos[q], dy = pos[p + 1] - pos[q + 1], dz = pos[p + 2] - pos[q + 2];
                length[t * 3 + e] = Math.sqrt(dx * dx + dy * dy + dz * dz);
            }
        }
        across = neighbours();
        patch = new int[triangles];
        sum = new double[triangles * 3];
        size = new double[triangles];
        members = new int[triangles];
    }

    /**
     * The mesh with its vertices repeated along the sharp edges and a normal for each copy. Its {@code broken} values
     * are all 0.
     *
     * @param round 0 for broken rock to 1 for rounded
     */
    static RockMesh creased(RockMesh mesh, double round) {
        Creasing creasing = new Creasing(mesh);
        double grow = RockRelief.mix(GROW, ROUNDED_GROW, round);
        creasing.grow(cos(grow), cos(grow * SEED_PLAY));
        creasing.absorb();
        creasing.straighten();
        creasing.absorb();
        return creasing.split(mesh, cos(RockRelief.mix(SHARP, ROUNDED_SHARP, round)));
    }

    private static double cos(double degrees) {
        return Math.cos(Math.toRadians(degrees));
    }

    /** Where more than two triangles share an edge, as after a pinch, they are paired off in order. */
    private int[] neighbours() {
        int corners = triangles * 3;
        long vertices = 0;
        for (int v : indices) vertices = Math.max(vertices, v + 1);
        // per corner, the edge that starts there and the corner itself, in one number that sorts by edge
        long[] edges = new long[corners];
        for (int c = 0; c < corners; c++) {
            int a = indices[c], b = indices[c - c % 3 + (c + 1) % 3];
            edges[c] = (Math.min(a, b) * vertices + Math.max(a, b)) * corners + c;
        }
        Arrays.sort(edges);
        int[] found = new int[corners];
        Arrays.fill(found, -1);
        for (int i = 0; i + 1 < corners; i++) {
            if (edges[i] / corners != edges[i + 1] / corners) continue;
            int c = (int) (edges[i] % corners), d = (int) (edges[i + 1] % corners);
            found[c] = d / 3;
            found[d] = c / 3;
            i++;
        }
        return found;
    }

    // ---------- patches ----------

    /** Starts a patch at the largest triangle left and takes in what lies beside it, the best aligned first. */
    private void grow(double nearMean, double nearSeed) {
        long[] order = new long[triangles];
        for (int t = 0; t < triangles; t++) order[t] = ranked(-area[t], t);
        Arrays.sort(order);
        Arrays.fill(patch, -1);

        // every triangle is put down at most once from each of its sides
        Heap frontier = new Heap(triangles * 3 + 1);
        for (long ranked : order) {
            int seed = (int) ranked;
            if (patch[seed] >= 0) continue;
            int p = patches++;
            frontier.add(ranked(-1, seed));
            while (!frontier.isEmpty()) {
                int t = (int) frontier.poll();
                // the mean has moved since the triangle was put down here
                if (patch[t] >= 0 || t != seed && (turn(t, p) < nearMean || dot(t, seed) < nearSeed)) continue;
                add(t, p);
                for (int e = 0; e < 3; e++) {
                    int next = across[t * 3 + e];
                    if (next >= 0 && patch[next] < 0) frontier.add(ranked(-turn(next, p), next));
                }
            }
        }
    }

    /** One number that sorts by the value and then by the index, which is in its low half. */
    private static long ranked(double value, int index) {
        int bits = Float.floatToIntBits((float) value + 0f);
        // the bits of negative floats run the wrong way
        bits ^= (bits >> 31) & 0x7FFFFFFF;
        return (long) bits << 32 | index;
    }

    /** The smallest number first. */
    private static final class Heap {

        private final long[] items;
        private int count;

        Heap(int room) {
            items = new long[room];
        }

        boolean isEmpty() {
            return count == 0;
        }

        void add(long item) {
            int i = count++;
            for (; i > 0 && items[(i - 1) / 2] > item; i = (i - 1) / 2) items[i] = items[(i - 1) / 2];
            items[i] = item;
        }

        long poll() {
            long first = items[0], last = items[--count];
            int i = 0;
            for (int child = 1; child < count; child = 2 * i + 1) {
                if (child + 1 < count && items[child + 1] < items[child]) child++;
                if (items[child] >= last) break;
                items[i] = items[child];
                i = child;
            }
            items[i] = last;
            return first;
        }
    }

    private void add(int t, int p) {
        patch[t] = p;
        for (int d = 0; d < 3; d++) sum[p * 3 + d] += area[t] * unit[t * 3 + d];
        size[p] += area[t];
        members[p]++;
    }

    private void remove(int t) {
        int p = patch[t];
        for (int d = 0; d < 3; d++) sum[p * 3 + d] -= area[t] * unit[t * 3 + d];
        size[p] -= area[t];
        members[p]--;
    }

    /** Cosine of the angle between a triangle and the mean of a patch. */
    private double turn(int t, int p) {
        double x = sum[p * 3], y = sum[p * 3 + 1], z = sum[p * 3 + 2];
        double norm = Math.sqrt(x * x + y * y + z * z);
        return norm == 0 ? 0 : (unit[t * 3] * x + unit[t * 3 + 1] * y + unit[t * 3 + 2] * z) / norm;
    }

    private double dot(int s, int t) {
        return unit[s * 3] * unit[t * 3] + unit[s * 3 + 1] * unit[t * 3 + 1] + unit[s * 3 + 2] * unit[t * 3 + 2];
    }

    /** Cosine of the angle between the means of two patches. */
    private double between(int p, int q) {
        double x = sum[p * 3], y = sum[p * 3 + 1], z = sum[p * 3 + 2];
        double a = sum[q * 3], b = sum[q * 3 + 1], c = sum[q * 3 + 2];
        double lengths = Math.sqrt((x * x + y * y + z * z) * (a * a + b * b + c * c));
        return lengths == 0 ? 0 : (x * a + y * b + z * c) / lengths;
    }

    /** Gives bevels, slivers and lone triangles to the patch beside them that they fit best, until none is left. */
    private void absorb() {
        double whole = 0;
        for (double a : area) whole += a;
        double apart = cos(APART), large = whole * LARGE;

        // the triangles of each patch, as a chain through them
        int[] first = new int[patches], last = new int[patches], next = new int[triangles];
        long[] order = new long[patches];
        double[] shared = new double[patches];
        int[] beside = new int[patches];
        for (boolean changed = true; changed; ) {
            changed = false;
            Arrays.fill(first, -1);
            for (int t = triangles - 1; t >= 0; t--) {
                int p = patch[t];
                if (first[p] < 0) last[p] = t;
                next[t] = first[p];
                first[p] = t;
            }
            for (int p = 0; p < patches; p++) order[p] = ranked(size[p], p);
            Arrays.sort(order);

            for (long ranked : order) {
                int p = (int) ranked, count = 0;
                if (first[p] < 0) continue;
                for (int t = first[p]; t >= 0; t = next[t]) {
                    for (int e = 0; e < 3; e++) {
                        int n = across[t * 3 + e];
                        if (n < 0 || patch[n] == p) continue;
                        if (shared[patch[n]] == 0) beside[count++] = patch[n];
                        shared[patch[n]] += length[t * 3 + e] + 1e-9;
                    }
                }
                int best = -1;
                double score = 0;
                boolean lone = members[p] <= 2 && size[p] < large;
                for (int i = 0; i < count; i++) {
                    int q = beside[i];
                    double cos = between(p, q);
                    // a patch without area has no direction to be apart by
                    boolean fits = cos > apart || size[p] <= 0;
                    double worth = shared[q] * (Math.max(0, cos - apart) + .05);
                    if (fits && (lone || size[p] < SMALL_SHARE * size[q]) && worth > score) {
                        score = worth;
                        best = q;
                    }
                    shared[q] = 0;
                }
                if (best < 0) continue;
                for (int t = first[p]; t >= 0; t = next[t]) {
                    remove(t);
                    add(t, best);
                }
                next[last[best]] = first[p];
                last[best] = last[p];
                first[p] = -1;
                changed = true;
            }
        }
    }

    /** A triangle goes over to the patch that more of its edges' length touches, so that borders do not zigzag. */
    private void straighten() {
        double play = cos(BORDER_PLAY);
        for (int round = 0; round < ROUNDS; round++) {
            for (int t = 0; t < triangles; t++) {
                int own = patch[t];
                double held = 0;
                for (int e = 0; e < 3; e++) {
                    int next = across[t * 3 + e];
                    if (next >= 0 && patch[next] == own) held += length[t * 3 + e];
                }
                for (int e = 0; e < 3; e++) {
                    int next = across[t * 3 + e];
                    if (next < 0 || patch[next] == own) continue;
                    int other = patch[next];
                    double touching = 0;
                    for (int f = 0; f < 3; f++) {
                        int n = across[t * 3 + f];
                        if (n >= 0 && patch[n] == other) touching += length[t * 3 + f];
                    }
                    double fit = turn(t, other);
                    if (touching > held && (fit > play || fit >= turn(t, own))) {
                        remove(t);
                        add(t, other);
                        break;
                    }
                }
            }
        }
    }

    // ---------- vertices ----------

    /**
     * One copy of each vertex for every run of the triangles around it: two that share an edge are in one run unless
     * their patches are turned from each other by the sharp angle. Each copy has the mean normal of its run, larger
     * triangles counting for more. A sharp border that leads into a gentle bend thus ends at a vertex, where the way
     * round it joins its two sides again.
     */
    private RockMesh split(RockMesh mesh, double smooth) {
        int vertices = mesh.vertices(), corners = indices.length;
        int[] start = new int[vertices + 1];
        for (int v : indices) start[v + 1]++;
        int most = 0;
        for (int v = 0; v < vertices; v++) {
            most = Math.max(most, start[v + 1]);
            start[v + 1] += start[v];
        }
        int[] around = new int[corners];
        int[] filled = new int[vertices];
        for (int c = 0; c < corners; c++) around[start[indices[c]] + filled[indices[c]]++] = c;

        int[] result = new int[corners];
        int[] source = new int[corners];
        float[] normals = new float[corners * 3];
        int made = 0;
        // of the corners at one vertex, counted from the first
        int[] run = new int[most], copy = new int[most];
        double[] total = new double[most * 3];
        for (int v = 0; v < vertices; v++) {
            int from = start[v], count = start[v + 1] - from;
            for (int i = 0; i < count; i++) run[i] = i;
            for (int i = 0; i < count; i++) {
                int c = around[from + i], t = c / 3;
                // the two edges of the triangle that end here
                for (int e = 0; e < 3; e += 2) {
                    int n = across[t * 3 + (c + e) % 3];
                    if (n < 0 || patch[n] != patch[t] && between(patch[n], patch[t]) < smooth) continue;
                    for (int j = 0; j < count; j++) {
                        if (around[from + j] / 3 == n) run[find(run, i)] = find(run, j);
                    }
                }
            }
            Arrays.fill(total, 0, count * 3, 0);
            for (int i = 0; i < count; i++) {
                int root = find(run, i), t = around[from + i] / 3;
                for (int d = 0; d < 3; d++) total[root * 3 + d] += area[t] * unit[t * 3 + d];
            }
            Arrays.fill(copy, 0, count, -1);
            for (int i = 0; i < count; i++) {
                int root = find(run, i);
                if (copy[root] < 0) {
                    copy[root] = made;
                    double x = total[root * 3], y = total[root * 3 + 1], z = total[root * 3 + 2];
                    double norm = Math.sqrt(x * x + y * y + z * z);
                    // a run without area still needs a unit normal
                    normals[made * 3]     = norm == 0 ? 0 : (float) (x / norm);
                    normals[made * 3 + 1] = norm == 0 ? 1 : (float) (y / norm);
                    normals[made * 3 + 2] = norm == 0 ? 0 : (float) (z / norm);
                    source[made++] = v;
                }
                result[around[from + i]] = copy[root];
            }
        }

        float[] positions = new float[made * 3];
        for (int i = 0; i < made; i++) System.arraycopy(mesh.positions(), source[i] * 3, positions, i * 3, 3);
        return new RockMesh(positions, Arrays.copyOf(normals, made * 3), new float[made], result, mesh.cell());
    }

    private static int find(int[] parent, int a) {
        while (parent[a] != a) {
            parent[a] = parent[parent[a]];
            a = parent[a];
        }
        return a;
    }
}
