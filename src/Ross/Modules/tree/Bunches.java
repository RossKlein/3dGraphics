package Ross.Modules.tree;

import java.util.ArrayList;
import java.util.List;

/** Flat pictures of leaves that are gathered first, so that several which lie together can be drawn as a single one. */
final class Bunches {

    /** How many are drawn as one, about, and how large that is by the area of them all, of which some hide others. */
    private static final int    TOGETHER = 5;
    private static final double COVER = .80;
    private static final int    ROUNDS = 4;

    private record Bunch(V at, V facing, V across, double size, Leaves.Lit lit) { }

    private final List<Bunch> all = new ArrayList<>();

    void add(V at, V facing, V across, double size, Leaves.Lit lit) { all.add(new Bunch(at, facing, across, size, lit)); }

    /** @param more by which share they are lighter */
    void mesh(TreeMesh mesh, int layer, double more) {
        if (all.isEmpty()) return;
        for (List<Bunch> group : groups()) {
            V      at = new V(0, 0, 0), facing = at, middle = at;
            double area = 0, open = 0, tint = 0;
            for (Bunch one : group) {
                double part = one.size * one.size;
                at     = at.plus(one.at, part);
                facing = facing.plus(one.facing, part);
                middle = middle.plus(one.lit.middle(), part);
                open  += part * one.lit.open();
                tint  += part * one.lit.tint();
                area  += part;
            }
            Leaves.card(mesh, layer, at.times(1 / area), facing.unit(), group.get(0).across, COVER * Math.sqrt(area),
                    new Leaves.Lit(middle.times(1 / area), open / area, tint / area), more);
        }
    }

    /** Those that lie together: each belongs to the nearest of some middles, which start far apart and are then moved. */
    private List<List<Bunch>> groups() {
        int     count = Math.max(1, Math.round(all.size() / (float) TOGETHER));
        List<V> middles = new ArrayList<>(List.of(all.get(0).at));
        double[] off = new double[all.size()];
        for (int i = 0; i < off.length; i++) off[i] = Double.MAX_VALUE;
        while (middles.size() < count) {
            int furthest = 0;
            for (int i = 0; i < off.length; i++) {
                off[i] = Math.min(off[i], all.get(i).at.to(middles.get(middles.size() - 1)));
                if (off[i] > off[furthest]) furthest = i;
            }
            middles.add(all.get(furthest).at);
        }
        List<List<Bunch>> groups = List.of();
        for (int round = 0; round < ROUNDS; round++) {
            groups = new ArrayList<>();
            for (int i = 0; i < count; i++) groups.add(new ArrayList<>());
            for (Bunch one : all) {
                int best = 0;
                for (int i = 1; i < count; i++) if (one.at.to(middles.get(i)) < one.at.to(middles.get(best))) best = i;
                groups.get(best).add(one);
            }
            for (int i = 0; i < count; i++) {
                if (groups.get(i).isEmpty()) continue;
                V sum = new V(0, 0, 0);
                for (Bunch one : groups.get(i)) sum = sum.plus(one.at);
                middles.set(i, sum.times(1.0 / groups.get(i).size()));
            }
        }
        groups.removeIf(List::isEmpty);
        return groups;
    }
}