package Ross.Modules.rock;

import Ross.Modules.Check;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The promises of a world's rocks: they have no holes, and the seed decides them. */
public final class RockTest {

    private static final long SEED = 26710;

    public static void main(String[] args) {
        Check.run("every rock of a catalog is closed at every level of detail", 60_000, RockTest::closed);
        Check.run("the same seed gives the same rocks", 60_000, RockTest::repeatable);
        Check.finish();
    }

    private static void closed() {
        new RockCatalog(SEED).kinds().parallelStream().forEach(kind -> {
            RockMesh[] levels = make(kind);
            for (int level = 0; level < levels.length; level++) mustBeClosed(levels[level], kind, level);
        });
    }

    /**
     * Every edge is shared by an even number of triangles. Edges are told apart by where their ends are, as the vertices
     * along a sharp edge are repeated.
     */
    private static void mustBeClosed(RockMesh mesh, RockKind kind, int level) {
        int[] indices = mesh.indices();
        int[] place = places(mesh);
        long[] edges = new long[indices.length];
        for (int t = 0; t < indices.length; t += 3) {
            for (int e = 0; e < 3; e++) {
                int a = place[indices[t + e]], b = place[indices[t + (e + 1) % 3]];
                edges[t + e] = (long) Math.min(a, b) << 32 | Math.max(a, b);
            }
        }
        Arrays.sort(edges);
        int holes = 0;
        for (int i = 0, next; i < edges.length; i = next) {
            next = i + 1;
            while (next < edges.length && edges[next] == edges[i]) next++;
            if ((next - i) % 2 != 0) holes++;
        }
        if (indices.length == 0 || holes != 0) {
            throw new AssertionError(holes + " open edges at level " + level + " of " + kind);
        }
    }

    /** Per vertex, the first vertex that is in exactly the same position. */
    private static int[] places(RockMesh mesh) {
        float[] p = mesh.positions();
        Map<List<Float>, Integer> first = new HashMap<>();
        int[] place = new int[mesh.vertices()];
        for (int v = 0; v < place.length; v++) {
            int vertex = v;
            place[v] = first.computeIfAbsent(List.of(p[v * 3], p[v * 3 + 1], p[v * 3 + 2]), at -> vertex);
        }
        return place;
    }

    private static void repeatable() {
        List<RockKind> first = new RockCatalog(SEED).kinds(), second = new RockCatalog(SEED).kinds();
        if (!first.equals(second)) throw new AssertionError("two different catalogs from seed " + SEED);

        // One of each form, the largest of it apart from the slow huge ones, and one wall. Side by side as well as
        // twice over, as workers make rocks at the same time.
        Map<RockKind.Form, RockKind> sample = new HashMap<>();
        for (RockKind kind : first) {
            boolean slow = kind.size() == RockSize.COLOSSAL || kind.size() == RockSize.HUGE && kind.form() != RockKind.Form.FACE;
            if (!slow) sample.putIfAbsent(kind.form(), kind);
        }
        sample.values().parallelStream().forEach(kind -> {
            RockMesh[] one = make(kind), other = make(kind);
            for (int level = 0; level < one.length; level++) {
                RockMesh a = one[level], b = other[level];
                boolean same = Arrays.equals(a.positions(), b.positions())
                        && Arrays.equals(a.normals(), b.normals())
                        && Arrays.equals(a.tone(), b.tone())
                        && Arrays.equals(a.crack(), b.crack())
                        && Arrays.equals(a.open(), b.open())
                        && Arrays.equals(a.indices(), b.indices());
                if (!same) throw new AssertionError("two different meshes at level " + level + " of " + kind);
            }
        });
    }

    private static RockMesh[] make(RockKind kind) {
        return RockLibrary.make(kind, () -> false);
    }
}
