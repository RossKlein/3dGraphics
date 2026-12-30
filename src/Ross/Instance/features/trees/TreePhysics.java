package Ross.Instance.features.trees;

import Ross.Modules.physics.Collider;
import Ross.Modules.physics.Group;
import Ross.Modules.physics.PhysicsFeature;
import Ross.Modules.physics.Reach;
import Ross.Modules.physics.Solid;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.scatter.Squares;
import Ross.Modules.tree.Stand;
import Ross.Modules.tree.TreeMesh;
import Ross.Modules.tree.TreeSquare;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import static Ross.Modules.tree.TreeSquare.LOOK;
import static Ross.Modules.tree.TreeSquare.PLACE;

/**
 * Trunks and limbs as something to touch; boughs, twigs and leaves are not. A copy shares the shape of its kind, turned, stretched and
 * tilted. One that leans, or comes bent out of a slope, is not quite that: its limbs may be metres off at their ends. So close by it gets a
 * shape of its own, with its points where the vertex shader has them, whose constants have to stay the same. The wind is left out of it.
 */
final class TreePhysics implements PhysicsFeature<TreePhysics.Tree> {

    /** @param level {@link #OWN} or {@link #SHARED} */
    record Tree(SquareKey square, int index, int level) { }

    private static final int OWN = 0, SHARED = 1;

    /** Metres from what moves within which a tree may have a shape of its own, how many times as far that stays, and metres per second from which on there is none. */
    private static final double OWN_WITHIN = 20, STAYS = 1.5, FAST = 200;
    /** Metres that the shared shape may be off for that. */
    private static final double OFF = 0.1;
    /** Metres up to which a tree leans on its slope, as {@code ROOTS} in {@code tree/record.glsl}. */
    private static final double ROOTS = 9;
    /** Metres that the buttresses reach from the trunk, about. */
    private static final double FOOT = 3;

    private static final TreeSquare.Trees LAYER = TreeSquare.Trees.TREES;

    private record Shape(float[] positions, int[] indices, Solid solid, double wide) { }

    private final Squares squares;
    /** Of each of {@link Stand#SHAPES}, null for those without a trunk that would stop anything. */
    private final Shape[] shapes = new Shape[Stand.SHAPES.size()];
    /** Metres that the limbs of any reach from the foot, before it is stretched. */
    private double widest;

    TreePhysics(Squares squares) { this.squares = squares; }

    @Override public Group group() { return Group.SOLID; }

    /** Makes one of the shapes. On a worker, for each once, before the world is shown. */
    void add(int shape) {
        TreeMesh wood = Stand.SHAPES.get(shape).solid();
        if (wood == null) return;
        float[] positions = wood.positions();
        int[]   indices   = wood.corners();
        double  wide = 0;
        for (int i = 0; i < positions.length; i += 3) wide = Math.max(wide, Math.hypot(positions[i], positions[i + 2]));
        shapes[shape] = new Shape(positions, indices, new Solid(positions, indices), wide);
        synchronized (this) { widest = Math.max(widest, wide); }
    }

    // ---- Which trees ---------------------------------------------------------

    /** How a tree stands in the world, read from its square. */
    private final class Stands {
        final Shape  shape;
        final double x, y, z, tall, wide, cos, sin, half, riseX, riseZ, leanX, leanZ, bend, straight;
        /** Metres to a metre of height that the shared shape is tilted. */
        final double tiltX, tiltZ;

        Stands(TreeSquare square, int i) {
            float[] place = square.place();
            int[]   look  = square.look();
            int     at = i * PLACE, to = i * LOOK;
            shape = shapes[square.kind()[i]];
            x     = square.key().minX() + place[at];
            y     = place[at + 1];
            z     = square.key().minZ() + place[at + 2];
            tall  = place[at + 3];
            wide  = Float.intBitsToFloat(look[to + TreeSquare.WIDE]);
            cos   = square.cos(i);
            sin   = square.sin(i);
            half  = Math.atan2(look[to] >> 16, look[to + 1] >> 16);
            riseX = Float.intBitsToFloat(look[to + TreeSquare.RISE_X]);
            riseZ = Float.intBitsToFloat(look[to + TreeSquare.RISE_Z]);
            leanX = Float.intBitsToFloat(look[to + TreeSquare.LEAN_X]);
            leanZ = Float.intBitsToFloat(look[to + TreeSquare.LEAN_Z]);
            bend  = Float.intBitsToFloat(look[to + TreeSquare.BEND]);
            straight = Float.intBitsToFloat(look[to + TreeSquare.STRAIGHT]);
            double top = shape == null ? 1 : shape.solid.box()[4] * tall;
            tiltX = leanX - riseX * bend * bowed(top) / top;
            tiltZ = leanZ - riseZ * bend * bowed(top) / top;
        }

        /** Metres that the trunk has moved away from the slope at a height, for each that the slope rises to a metre. */
        double bowed(double up) { return straight * (1 - Math.exp(-up / straight)); }

        /** Metres that the shared shape is off somewhere, about: along the trunk, at the ends of the limbs, which it tilts with that, and at the roots. */
        double off() {
            double most = Math.max(Math.hypot(tiltX, tiltZ) * shape.wide, Math.hypot(riseX, riseZ) * FOOT) * wide, top = shape.solid.box()[4] * tall;
            for (int k = 1; k < 8; k++) {
                double up = top * k / 8, bowed = bowed(up) * bend;
                most = Math.max(most, Math.hypot(leanX * up - riseX * bowed - tiltX * up, leanZ * up - riseZ * bowed - tiltZ * up));
            }
            return most;
        }

        Reach.Box box() {
            double r = shape.wide * wide, high = shape.solid.box()[4] * tall, overX = tiltX * high, overZ = tiltZ * high;
            return new Reach.Box(x - r + Math.min(0, overX), y + Math.min(shape.solid.box()[1] * tall, 0) - r * Math.hypot(riseX, riseZ) * 0.2, z - r + Math.min(0, overZ),
                    x + r + Math.max(0, overX), y + high, z + r + Math.max(0, overZ));
        }
    }

    private record Near(Tree tree, double away) { }

    @Override
    public List<Tree> near(Reach reach, Predicate<Tree> made) {
        List<Near> found = new ArrayList<>();
        double out = reach.thick() + 2 * widest, side = LAYER.tile();
        int fromX = (int) Math.floor((reach.x() + Math.min(0, reach.alongX()) - out) / side), toX = (int) Math.floor((reach.x() + Math.max(0, reach.alongX()) + out) / side);
        int fromZ = (int) Math.floor((reach.z() + Math.min(0, reach.alongZ()) - out) / side), toZ = (int) Math.floor((reach.z() + Math.max(0, reach.alongZ()) + out) / side);
        for (int z = fromZ; z <= toZ; z++) {
            for (int x = fromX; x <= toX; x++) {
                SquareKey  key    = new SquareKey(LAYER, x, z);
                TreeSquare square = (TreeSquare) squares.square(key);
                if (square == null || square.count() == 0) continue;
                double wide = 2 * widest;
                if (reach.away(new Reach.Box(key.minX() - wide, square.minY(), key.minZ() - wide, key.minX() + side + wide, square.maxY(), key.minZ() + side + wide)) > 0) continue;
                for (int i = 0; i < square.count(); i++) {
                    if (shapes[square.kind()[i]] == null) continue;
                    Stands    stands = new Stands(square, i);
                    Reach.Box box    = stands.box();
                    if (reach.away(box) > 0) continue;
                    double away = reach.near(box);
                    boolean own = reach.speed() < FAST && away < OWN_WITHIN * (made.test(new Tree(key, i, OWN)) ? STAYS : 1) && stands.off() > OFF;
                    found.add(new Near(new Tree(key, i, own ? OWN : SHARED), away));
                }
            }
        }
        found.sort(Comparator.comparingDouble(Near::away));
        return found.stream().map(Near::tree).toList();
    }

    @Override
    public double away(Reach reach, Tree tree) {
        TreeSquare square = (TreeSquare) squares.square(tree.square);
        return square == null ? Double.MAX_VALUE : reach.away(new Stands(square, tree.index).box());
    }

    @Override public boolean same(Tree one, Tree other) { return one.index == other.index && one.square.equals(other.square); }

    // ---- Their shapes --------------------------------------------------------

    @Override
    public Collider make(Tree tree) {
        TreeSquare square = (TreeSquare) squares.square(tree.square);
        if (square == null) return null;
        Stands it = new Stands(square, tree.index);
        if (tree.level == OWN) return Solid.single(placed(it), it.shape.indices, it.x, it.y, it.z, OWN);
        // first the turn about the trunk, then the shortest one that tilts it over
        double length = Math.sqrt(it.tiltX * it.tiltX + 1 + it.tiltZ * it.tiltZ), up = 1 / length;
        double w = Math.sqrt((1 + up) / 2), x = it.tiltZ / length / (2 * w), z = -it.tiltX / length / (2 * w);
        double c = Math.cos(it.half), s = Math.sin(it.half);
        return it.shape.solid.copy(it.x, it.y, it.z, new double[] {x * c - z * s, w * s, z * c + x * s, w * c}, it.wide, it.tall, SHARED);
    }

    /** The points of a tree as the vertex shader places them, without wind, from its foot. */
    private static float[] placed(Stands it) {
        float[] from = it.shape.positions, out = new float[from.length];
        double  cos = it.cos * it.wide, sin = it.sin * it.wide;
        for (int v = 0; v < from.length; v += 3) {
            double awayX = cos * from[v] + sin * from[v + 2], awayZ = -sin * from[v] + cos * from[v + 2], h = from[v + 1];
            double up = Math.max(h * it.tall, 0), bowed = it.bowed(up) * it.bend, t = Math.max(0, Math.min(1, h / ROOTS));
            out[v]     = (float) (awayX + it.leanX * up - it.riseX * bowed);
            out[v + 1] = (float) (h * it.tall + (it.riseX * awayX + it.riseZ * awayZ) * (1 - t * t * (3 - 2 * t)));
            out[v + 2] = (float) (awayZ + it.leanZ * up - it.riseZ * bowed);
        }
        return out;
    }

    @Override
    public void close() {
        for (Shape shape : shapes) if (shape != null) shape.solid.close();
    }
}
