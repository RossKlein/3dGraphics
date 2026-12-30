package Ross.Modules.nest;

import Ross.Modules.tree.Detail;
import Ross.Modules.tree.Perch;
import Ross.Modules.tree.Stand;
import Ross.Modules.tree.TreeMesh;
import Ross.Modules.tree.TreeParts;
import Ross.Modules.tree.TreeSquare;
import Ross.Modules.tree.V;

import java.util.List;
import java.util.stream.Stream;

/**
 * The best place for a nest on a tree: a sturdy limb, high up, with as few leaves as possible between it and where one comes from. Always the
 * same one for a tree.
 *
 * @param open 0 to 1: how much of the nest can be seen from there
 */
public record NestSite(Nest nest, double open) {

    /** Metres from the middle of the nest that have to be free, a little more than it is wide, and rays across that. */
    private static final double WIDE = .7;
    private static final int    ACROSS = 11;
    /** Metres above the limb from which on something is in the way. That is within the bowl, or boughs would go through it. */
    private static final double ABOVE = .12;
    /** What a place high up in the crown and one on a thick limb are worth, where a free view is 1. */
    private static final double HIGH = .25, STURDY = .1;
    /** Metres of radius that are as good as more. */
    private static final double THICK = .3;

    /** @param triangles nine numbers each, and {@code middles} their middle and how far they reach from it; all from the foot, in the world */
    private record Crown(double[] triangles, double[] middles, int count) { }

    /**
     * @param ahead unit vector that one comes down along
     * @return null if nothing could be put on it. Takes up to a second, as it grows the tree with all its leaves
     */
    public static NestSite on(TreeSquare square, int tree, V ahead) {
        Stand.Shape shape   = Stand.SHAPES.get(square.kind()[tree]);
        List<Perch> perches = shape.perches();
        if (perches.isEmpty()) return null;
        Crown    crown = crown(shape.grow(Detail.NEAR), square, tree);
        V        back  = ahead.times(-1), right = back.square(V.UP), up = right.cross(back);
        double   top   = shape.height() * square.place()[tree * TreeSquare.PLACE + 3], most = -1e9;
        NestSite best  = null;
        for (Perch perch : perches) {
            V      at    = square.placed(tree, perch.at());
            double open  = open(crown, at, back, right, up);
            double score = open + HIGH * at.y() / top + STURDY * Math.min(1, perch.radius() / THICK);
            if (score <= most) continue;
            most = score;
            best = new NestSite(new Nest(square.foot(tree), perch.at(), at, square.own(tree)), open);
        }
        return best;
    }

    private static Crown crown(TreeParts parts, TreeSquare square, int tree) {
        List<TreeMesh> meshes = Stream.of(parts.wood(), parts.lianas(), parts.leaves()).flatMap(List::stream).toList();
        int            count  = meshes.stream().mapToInt(TreeMesh::triangles).sum(), n = 0;
        double[]       triangles = new double[9 * count], middles = new double[4 * count];
        for (TreeMesh mesh : meshes) {
            float[] positions = mesh.positions();
            int[]   corners   = mesh.corners();
            double[] placed   = new double[positions.length];
            for (int i = 0; i < positions.length; i += 3) {
                V at = square.placed(tree, new V(positions[i], positions[i + 1], positions[i + 2]));
                placed[i]     = at.x();
                placed[i + 1] = at.y();
                placed[i + 2] = at.z();
            }
            for (int i = 0; i < corners.length; i += 3, n++) {
                for (int k = 0; k < 3; k++) {
                    for (int axis = 0; axis < 3; axis++) {
                        double value = placed[3 * corners[i + k] + axis];
                        triangles[9 * n + 3 * k + axis] = value;
                        middles[4 * n + axis] += value / 3;
                    }
                }
                double reach = 0;
                for (int k = 0; k < 3; k++) {
                    int at = 9 * n + 3 * k;
                    reach = Math.max(reach, Math.hypot(Math.hypot(triangles[at] - middles[4 * n], triangles[at + 1] - middles[4 * n + 1]), triangles[at + 2] - middles[4 * n + 2]));
                }
                middles[4 * n + 3] = reach;
            }
        }
        return new Crown(triangles, middles, count);
    }

    /** The share of rays from all over the nest that get out of the crown. */
    private static double open(Crown crown, V at, V back, V right, V up) {
        boolean[] hidden = new boolean[ACROSS * ACROSS];
        V         from   = at.plus(V.UP, ABOVE);
        double[]  m      = crown.middles, t = crown.triangles;
        for (int n = 0; n < crown.count; n++) {
            double x = m[4 * n] - from.x(), y = m[4 * n + 1] - from.y(), z = m[4 * n + 2] - from.z(), reach = m[4 * n + 3];
            double along = x * back.x() + y * back.y() + z * back.z(), near = WIDE + reach;
            if (along < -near || x * x + y * y + z * z - along * along > near * near) continue;
            // the corners as the rays see them, which are points there
            int    k  = 9 * n;
            double ax = seen(t, k, from, right), ay = seen(t, k, from, up), bx = seen(t, k + 3, from, right), by = seen(t, k + 3, from, up);
            double cx = seen(t, k + 6, from, right), cy = seen(t, k + 6, from, up), area = (bx - ax) * (cy - ay) - (cx - ax) * (by - ay);
            if (Math.abs(area) < 1e-9) continue;
            double az = seen(t, k, from, back), bz = seen(t, k + 3, from, back), cz = seen(t, k + 6, from, back);
            for (int i = 0; i < hidden.length; i++) {
                double px = WIDE * (2.0 * (i % ACROSS) / (ACROSS - 1) - 1), py = WIDE * (2.0 * (i / ACROSS) / (ACROSS - 1) - 1);
                if (hidden[i] || px * px + py * py > 1.01 * WIDE * WIDE) continue;
                double b = ((px - ax) * (cy - ay) - (cx - ax) * (py - ay)) / area, c = ((bx - ax) * (py - ay) - (px - ax) * (by - ay)) / area;
                hidden[i] = b >= 0 && c >= 0 && b + c <= 1 && az + b * (bz - az) + c * (cz - az) > 0;
            }
        }
        int all = 0, free = 0;
        for (int i = 0; i < hidden.length; i++) {
            double px = 2.0 * (i % ACROSS) / (ACROSS - 1) - 1, py = 2.0 * (i / ACROSS) / (ACROSS - 1) - 1;
            if (px * px + py * py > 1.01) continue;
            all++;
            if (!hidden[i]) free++;
        }
        return free / (double) all;
    }

    /** How far a corner is from a place along an axis. */
    private static double seen(double[] t, int at, V from, V axis) {
        return (t[at] - from.x()) * axis.x() + (t[at + 1] - from.y()) * axis.y() + (t[at + 2] - from.z()) * axis.z();
    }
}