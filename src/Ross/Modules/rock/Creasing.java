package Ross.Modules.rock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Decides where the edges of a mesh are lit as edges, once for the whole mesh: its triangles are split into patches of
 * nearly one direction, and an edge is sharp where two patches meet, all along it. A vertex on such an edge is repeated,
 * with the normal of each side. On broken rock a patch takes the light as one flat face; on rounded rock the patches are
 * wider, and their corners keep normals of their own.
 *
 * <p>Deciding at each vertex by itself would leave an edge sharp at one end and smooth at the other, which shows as a
 * wedge of light across a triangle.
 */
final class Creasing {

    /**
     * How far a triangle may be turned from the mean of the patch it grows into, and how far two patches have to be
     * turned from each other for their border to be sharp, in degrees: for broken rock and for rounded.
     */
    private static final double GROW = 20, ROUNDED_GROW = 35;
    private static final double SHARP = 12, ROUNDED_SHARP = 40;
    /** Share of the normal of a corner of broken rock that is the patch's; the rest is the corner's own. */
    private static final double FLATNESS = .85;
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
    /** Per patch: the normals of its triangles, each as long as its area, added up; its area; its triangles. */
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
        return creasing.split(mesh, cos(RockRelief.mix(SHARP, ROUNDED_SHARP, round)), FLATNESS * (1 - round));
    }

    private static double cos(double degrees) {
        return Math.cos(Math.toRadians(degrees));
    }

    /** Where more than two triangles share an edge, as after a pinch, they are paired off in order. */
    private int[] neighbours() {
        int corners = triangles * 3;
        long[][] edges = new long[corners][];
        for (int c = 0; c < corners; c++) {
            int a = indices[c], b = indices[c - c % 3 + (c + 1) % 3];
            edges[c] = new long[] {(long) Math.min(a, b) << 32 | Math.max(a, b), c};
        }
        Arrays.sort(edges, Comparator.<long[]>comparingLong(e -> e[0]).thenComparingLong(e -> e[1]));
        int[] found = new int[corners];
        Arrays.fill(found, -1);
        for (int i = 0; i + 1 < corners; i++) {
            if (edges[i][0] != edges[i + 1][0]) continue;
            int c = (int) edges[i][1], d = (int) edges[i + 1][1];
            found[c] = d / 3;
            found[d] = c / 3;
            i++;
        }
        return found;
    }

    // ---------- patches ----------

    /** Starts a patch at the largest triangle left and takes in what lies beside it, the best aligned first. */
    private void grow(double nearMean, double nearSeed) {
        Integer[] order = new Integer[triangles];
        for (int t = 0; t < triangles; t++) order[t] = t;
        Arrays.sort(order, Comparator.<Integer>comparingDouble(t -> -area[t]).thenComparingInt(t -> t));
        Arrays.fill(patch, -1);

        PriorityQueue<double[]> frontier = new PriorityQueue<>(
                Comparator.<double[]>comparingDouble(f -> -f[0]).thenComparingDouble(f -> f[1]));
        for (int seed : order) {
            if (patch[seed] >= 0) continue;
            int p = patches++;
            frontier.clear();
            frontier.add(new double[] {1, seed});
            while (!frontier.isEmpty()) {
                int t = (int) frontier.poll()[1];
                // the mean has moved since the triangle was put down here
                if (patch[t] >= 0 || t != seed && (turn(t, p) < nearMean || dot(t, seed) < nearSeed)) continue;
                add(t, p);
                for (int e = 0; e < 3; e++) {
                    int next = across[t * 3 + e];
                    if (next >= 0 && patch[next] < 0) frontier.add(new double[] {turn(next, p), next});
                }
            }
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

        for (boolean changed = true; changed; ) {
            changed = false;
            List<List<Integer>> of = new ArrayList<>(patches);
            for (int p = 0; p < patches; p++) of.add(new ArrayList<>());
            for (int t = 0; t < triangles; t++) of.get(patch[t]).add(t);
            Integer[] order = new Integer[patches];
            for (int p = 0; p < patches; p++) order[p] = p;
            Arrays.sort(order, Comparator.<Integer>comparingDouble(p -> size[p]).thenComparingInt(p -> p));

            double[] shared = new double[patches];
            List<Integer> beside = new ArrayList<>();
            for (int p : order) {
                if (of.get(p).isEmpty()) continue;
                beside.clear();
                for (int t : of.get(p)) {
                    for (int e = 0; e < 3; e++) {
                        int next = across[t * 3 + e];
                        if (next < 0 || patch[next] == p) continue;
                        if (shared[patch[next]] == 0) beside.add(patch[next]);
                        shared[patch[next]] += length[t * 3 + e] + 1e-9;
                    }
                }
                int best = -1;
                double score = 0;
                boolean lone = members[p] <= 2 && size[p] < large;
                for (int q : beside) {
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
                for (int t : of.get(p)) {
                    remove(t);
                    add(t, best);
                    of.get(best).add(t);
                }
                of.get(p).clear();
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
     * One copy of each vertex for every group of patches around it that are smooth with each other: all of a group are
     * turned less than the sharp angle from all others, so two patches farther apart never share a normal.
     */
    private RockMesh split(RockMesh mesh, double smooth, double flatness) {
        int vertices = mesh.vertices(), corners = indices.length;
        int[] start = new int[vertices + 1];
        for (int v : indices) start[v + 1]++;
        for (int v = 0; v < vertices; v++) start[v + 1] += start[v];
        int[] around = new int[corners];
        int[] filled = new int[vertices];
        for (int c = 0; c < corners; c++) around[start[indices[c]] + filled[indices[c]]++] = c;

        int[] result = new int[corners];
        int[] source = new int[corners];
        float[] normals = new float[corners * 3];
        int made = 0;
        List<List<Integer>> groups = new ArrayList<>();
        List<Integer> here = new ArrayList<>();
        for (int v = 0; v < vertices; v++) {
            here.clear();
            for (int i = start[v]; i < start[v + 1]; i++) {
                if (!here.contains(patch[around[i] / 3])) here.add(patch[around[i] / 3]);
            }
            // the large patches first, so that the small ones are the ones to fit in
            here.sort(Comparator.<Integer>comparingDouble(p -> -size[p]).thenComparingInt(p -> p));
            groups.clear();
            for (int p : here) {
                List<Integer> home = null;
                for (List<Integer> group : groups) {
                    if (group.stream().allMatch(q -> between(p, q) > smooth)) {
                        home = group;
                        break;
                    }
                }
                if (home == null) groups.add(home = new ArrayList<>());
                home.add(p);
            }

            for (List<Integer> group : groups) {
                double[] faces = new double[3], own = new double[3];
                for (int i = start[v]; i < start[v + 1]; i++) {
                    int t = around[i] / 3, p = patch[t];
                    if (!group.contains(p)) continue;
                    double norm = Math.sqrt(sum[p * 3] * sum[p * 3] + sum[p * 3 + 1] * sum[p * 3 + 1]
                            + sum[p * 3 + 2] * sum[p * 3 + 2]);
                    for (int d = 0; d < 3; d++) {
                        // the patch's direction counts by its whole area, so that a large face stays flat to its edge
                        if (norm > 0) faces[d] += size[p] * area[t] * sum[p * 3 + d] / norm;
                        own[d] += area[t] * unit[t * 3 + d];
                    }
                    result[around[i]] = made;
                }
                unitise(faces);
                unitise(own);
                double[] normal = new double[3];
                for (int d = 0; d < 3; d++) normal[d] = flatness * faces[d] + (1 - flatness) * own[d];
                if (!unitise(normal)) normal[1] = 1;
                for (int d = 0; d < 3; d++) normals[made * 3 + d] = (float) normal[d];
                source[made++] = v;
            }
        }

        float[] positions = new float[made * 3];
        for (int i = 0; i < made; i++) System.arraycopy(mesh.positions(), source[i] * 3, positions, i * 3, 3);
        return new RockMesh(positions, Arrays.copyOf(normals, made * 3), new float[made], result, mesh.cell());
    }

    /** Brings to length 1; false for a vector of no length, which is left as it is. */
    private static boolean unitise(double[] v) {
        double norm = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (norm == 0) return false;
        for (int d = 0; d < 3; d++) v[d] /= norm;
        return true;
    }
}
