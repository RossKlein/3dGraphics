package Ross.Modules.rock;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * Takes triangles out of a mesh one edge at a time, always the edge whose loss moves the surface least, measured as the
 * distance to the planes of the triangles that were there before (Garland and Heckbert, 1997). Thin parts and sharp
 * corners stay, which a coarser grid would have rounded away or lost altogether, and no hole can open.
 *
 * <p>Colours and openness are averaged over the vertices that are joined. One instance serves one thread; each call of
 * {@link #reduceTo} carries on from the last.
 */
final class MeshSimplifier {

    /**
     * How far a triangle may turn by one step, as the cosine of the angle. Each is tried in turn: a coarse level of a
     * grooved rock cannot be reached without letting some grooves fold shut.
     */
    private static final double[] MAX_TURNS = {.25, 0, -.2};
    /** Below this many triangles even the last resort does not merge tangles. */
    private static final int      SMALLEST = 16;
    /** How much a step that leaves thin slivers is put off. */
    private static final double SLIVER_PENALTY = .02;

    /** An edge that could go, as its two vertices were when it was measured. */
    private record Edge(double cost, int a, int b, int stampA, int stampB, double x, double y, double z)
            implements Comparable<Edge> {

        @Override
        public int compareTo(Edge other) {
            int order = Double.compare(cost, other.cost);
            if (order != 0) return order;
            // ties have to fall the same way every time, so that a rock is the same every time
            return a != other.a ? Integer.compare(a, other.a) : Integer.compare(b, other.b);
        }
    }

    private final double[] pos;
    /** Ten numbers per vertex: the upper half of the symmetric 4 x 4 matrix of squared distances to its planes. */
    private final double[] quadric;
    /** Tone, crack and open per vertex, and how many of the first vertices each stands for. */
    private final float[]  surface;
    private final float[]  weight;
    private final int[]    stamp;

    private final int[]     corners;
    private final boolean[] alive;
    private int             triangles;

    /** The triangles at each vertex. */
    private final int[][] around;
    private final int[]   valence;

    private final PriorityQueue<Edge> edges = new PriorityQueue<>();
    private final double              cell;
    private double                    maxTurn = MAX_TURNS[0];
    /** Set for the last resort, which lets the surface pinch where it is tangled. */
    private boolean                   pinching;

    MeshSimplifier(RockMesh mesh) {
        int vertices = mesh.vertices();
        pos     = new double[vertices * 3];
        quadric = new double[vertices * 10];
        surface = new float[vertices * 3];
        weight  = new float[vertices];
        stamp   = new int[vertices];
        corners = mesh.indices().clone();
        triangles = corners.length / 3;
        alive   = new boolean[triangles];
        around  = new int[vertices][8];
        valence = new int[vertices];
        cell    = mesh.cell();

        for (int i = 0; i < pos.length; i++) pos[i] = mesh.positions()[i];
        for (int v = 0; v < vertices; v++) {
            surface[v * 3]     = mesh.tone()[v];
            surface[v * 3 + 1] = mesh.crack()[v];
            surface[v * 3 + 2] = mesh.open()[v];
            weight[v] = 1;
        }
        for (int t = 0; t < alive.length; t++) {
            alive[t] = true;
            for (int e = 0; e < 3; e++) attach(corners[t * 3 + e], t);
            addPlane(t);
        }
        offerAll();
    }

    private void offerAll() {
        edges.clear();
        for (int t = 0; t < alive.length; t++) {
            if (!alive[t]) continue;
            for (int e = 0; e < 3; e++) {
                int a = corners[t * 3 + e], b = corners[t * 3 + (e + 1) % 3];
                if (a < b) offer(a, b);
            }
        }
    }

    /** Takes out edges until at most this many triangles are left, or none can go without harm. */
    void reduceTo(int target) {
        for (int pass = 0; pass <= MAX_TURNS.length; pass++) {
            pinching = pass == MAX_TURNS.length;
            maxTurn  = MAX_TURNS[Math.min(pass, MAX_TURNS.length - 1)];
            if (pinching) {
                if (triangles <= target * 2) break;
                edges.clear();
            }
            // an edge that was refused may be possible once its surroundings have changed
            for (int before = -1; triangles > target && triangles != before; ) {
                before = triangles;
                if (edges.isEmpty()) offerAll();
                while (triangles > target && !edges.isEmpty()) {
                    Edge edge = edges.poll();
                    if (stamp[edge.a] != edge.stampA || stamp[edge.b] != edge.stampB) continue;
                    if (joinable(edge)) join(edge);
                }
            }
        }
    }

    /**
     * What is left, as a mesh of its own.
     *
     * @param level how many times the grid cell has in effect been doubled
     */
    RockMesh mesh(int level) {
        int[] map = new int[weight.length];
        Arrays.fill(map, -1);
        int[] indices = new int[triangles * 3];
        int vertices = 0, i = 0;
        for (int t = 0; t < alive.length; t++) {
            if (!alive[t]) continue;
            for (int e = 0; e < 3; e++) {
                int v = corners[t * 3 + e];
                if (map[v] < 0) map[v] = vertices++;
                indices[i++] = map[v];
            }
        }

        double[] kept = new double[vertices * 3];
        float[] tone = new float[vertices], crack = new float[vertices], open = new float[vertices];
        for (int v = 0; v < map.length; v++) {
            int to = map[v];
            if (to < 0) continue;
            System.arraycopy(pos, v * 3, kept, to * 3, 3);
            tone[to]  = surface[v * 3];
            crack[to] = surface[v * 3 + 1];
            open[to]  = surface[v * 3 + 2];
        }
        float[] positions = new float[kept.length];
        for (int k = 0; k < kept.length; k++) positions[k] = (float) kept[k];
        return new RockMesh(positions, RockGenerator.normals(kept, indices), tone, crack, open, indices,
                cell * (1 << level));
    }

    // ---------- measuring ----------

    private void attach(int v, int t) {
        if (valence[v] == around[v].length) around[v] = Arrays.copyOf(around[v], valence[v] * 2);
        around[v][valence[v]++] = t;
    }

    private void detach(int v, int t) {
        for (int i = 0; i < valence[v]; i++) {
            if (around[v][i] == t) {
                around[v][i] = around[v][--valence[v]];
                return;
            }
        }
    }

    /** Adds the plane of a triangle to its corners, weighted by its area. */
    private void addPlane(int t) {
        double[] n = normal(pos(corners[t * 3]), pos(corners[t * 3 + 1]), pos(corners[t * 3 + 2]));
        double length = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        if (length == 0) return;
        double a = n[0] / length, b = n[1] / length, c = n[2] / length;
        double[] p = pos(corners[t * 3]);
        double d = -(a * p[0] + b * p[1] + c * p[2]);
        double[] plane = {a * a, a * b, a * c, a * d, b * b, b * c, b * d, c * c, c * d, d * d};
        for (int e = 0; e < 3; e++) {
            int v = corners[t * 3 + e];
            for (int i = 0; i < 10; i++) quadric[v * 10 + i] += plane[i] * length;
        }
    }

    private double[] pos(int v) {
        return new double[] {pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2]};
    }

    /** Across a triangle, as long as twice its area. */
    private static double[] normal(double[] a, double[] b, double[] c) {
        double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        double vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        return new double[] {uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx};
    }

    /** Finds where the edge's two vertices would best become one, and queues it at what that costs. */
    private void offer(int a, int b) {
        double[] q = new double[10];
        for (int i = 0; i < 10; i++) q[i] = quadric[a * 10 + i] + quadric[b * 10 + i];
        double[] pa = pos(a), pb = pos(b);
        double[] middle = {(pa[0] + pb[0]) / 2, (pa[1] + pb[1]) / 2, (pa[2] + pb[2]) / 2};
        double length = distanceSquared(pa, pb);

        double[] best = middle;
        double cost = error(q, middle);
        for (double[] p : new double[][] {pa, pb, minimum(q)}) {
            // far from the edge the planes are nearly parallel and the answer is noise, which would make a spike
            if (p == null || distanceSquared(p, middle) > length) continue;
            double e = error(q, p);
            if (e < cost) {
                cost = e;
                best = p;
            }
        }
        // among edges that cost next to nothing, as on a flat face, the short ones go first
        cost = Math.max(0, cost) + SLIVER_PENALTY * length * length;
        edges.add(new Edge(cost, a, b, stamp[a], stamp[b], best[0], best[1], best[2]));
    }

    private static double distanceSquared(double[] a, double[] b) {
        double x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
        return x * x + y * y + z * z;
    }

    private static double error(double[] q, double[] p) {
        double x = p[0], y = p[1], z = p[2];
        return q[0] * x * x + q[4] * y * y + q[7] * z * z + 2 * (q[1] * x * y + q[2] * x * z + q[5] * y * z
                + q[3] * x + q[6] * y + q[8] * z) + q[9];
    }

    /** The point with the least error, or null if there is no single one. */
    private static double[] minimum(double[] q) {
        double a = q[0], b = q[1], c = q[2], d = q[4], e = q[5], f = q[7];
        double det = a * (d * f - e * e) - b * (b * f - e * c) + c * (b * e - d * c);
        double trace = a + d + f;
        if (Math.abs(det) < 1e-6 * trace * trace * trace) return null;
        double x = -q[3], y = -q[6], z = -q[8];
        return new double[] {
                (x * (d * f - e * e) - b * (y * f - e * z) + c * (y * e - d * z)) / det,
                (a * (y * f - z * e) - x * (b * f - e * c) + c * (b * z - y * c)) / det,
                (a * (d * z - e * y) - b * (b * z - y * c) + x * (b * e - d * c)) / det};
    }

    // ---------- joining ----------

    /**
     * Whether the two vertices can become one without the surface pinching, tearing or folding over: they must share
     * exactly the two triangles of the edge and the two neighbours across them. Joining two vertices can never open a
     * hole, so as a last resort only the folding is checked.
     */
    private boolean joinable(Edge edge) {
        double[] to = {edge.x, edge.y, edge.z};
        if (pinching) return triangles > SMALLEST && keepsFacing(edge.a, edge.b, to) && keepsFacing(edge.b, edge.a, to);

        int shared = 0;
        for (int i = 0; i < valence[edge.a]; i++) {
            if (has(around[edge.a][i], edge.b)) shared++;
        }
        if (shared != 2) return false;

        int[] ofA = neighbours(edge.a), ofB = neighbours(edge.b);
        int common = 0;
        for (int n : ofA) {
            if (Arrays.binarySearch(ofB, n) < 0) continue;
            common++;
            if (valence[n] <= 3) return false;
        }
        // fewer than five neighbours between them would close a tetrahedron up into nothing
        if (common != 2 || ofA.length + ofB.length < 7) return false;

        return keepsFacing(edge.a, edge.b, to) && keepsFacing(edge.b, edge.a, to);
    }

    private boolean keepsFacing(int moved, int other, double[] to) {
        for (int i = 0; i < valence[moved]; i++) {
            int t = around[moved][i];
            if (has(t, other)) continue;
            double[][] p = new double[3][];
            for (int e = 0; e < 3; e++) p[e] = pos(corners[t * 3 + e]);
            double[] before = normal(p[0], p[1], p[2]);
            for (int e = 0; e < 3; e++) if (corners[t * 3 + e] == moved) p[e] = to;
            double[] after = normal(p[0], p[1], p[2]);
            double dot = before[0] * after[0] + before[1] * after[1] + before[2] * after[2];
            double lengths = Math.sqrt(distanceSquared(before, new double[3]) * distanceSquared(after, new double[3]));
            if (dot <= maxTurn * lengths) return false;
        }
        return true;
    }

    private boolean has(int t, int v) {
        return corners[t * 3] == v || corners[t * 3 + 1] == v || corners[t * 3 + 2] == v;
    }

    /** Sorted, each once. */
    private int[] neighbours(int v) {
        int[] all = new int[valence[v] * 2];
        int n = 0;
        for (int i = 0; i < valence[v]; i++) {
            for (int e = 0; e < 3; e++) {
                int u = corners[around[v][i] * 3 + e];
                if (u != v) all[n++] = u;
            }
        }
        Arrays.sort(all, 0, n);
        int kept = 0;
        for (int i = 0; i < n; i++) if (kept == 0 || all[kept - 1] != all[i]) all[kept++] = all[i];
        return Arrays.copyOf(all, kept);
    }

    /** Moves a to the chosen point and gives it everything of b. */
    private void join(Edge edge) {
        int a = edge.a, b = edge.b;
        pos[a * 3]     = edge.x;
        pos[a * 3 + 1] = edge.y;
        pos[a * 3 + 2] = edge.z;
        for (int i = 0; i < 10; i++) quadric[a * 10 + i] += quadric[b * 10 + i];
        float total = weight[a] + weight[b];
        for (int i = 0; i < 3; i++) {
            surface[a * 3 + i] = (surface[a * 3 + i] * weight[a] + surface[b * 3 + i] * weight[b]) / total;
        }
        weight[a] = total;

        for (int t : Arrays.copyOf(around[b], valence[b])) {
            if (has(t, a)) {
                alive[t] = false;
                triangles--;
                for (int e = 0; e < 3; e++) detach(corners[t * 3 + e], t);
            } else {
                for (int e = 0; e < 3; e++) if (corners[t * 3 + e] == b) corners[t * 3 + e] = a;
                attach(a, t);
            }
        }
        valence[b] = 0;
        stamp[a]++;
        stamp[b]++;
        for (int n : neighbours(a)) offer(Math.min(a, n), Math.max(a, n));
    }
}
