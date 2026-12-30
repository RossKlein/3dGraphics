package Ross.Modules.tree;

import Ross.Modules.texture.Noise;

import java.util.ArrayList;
import java.util.List;

/**
 * The leaves of one limb as seen from further off: noise says where round its boughs there are any, and no twig is
 * asked.
 */
final class Cloud {

    /** How much lighter the rims of far bunches are made, which have nothing over them. */
    private static final double RIM = .42;
    /** And flat pictures as a whole, which have no such rims. */
    static final double PALE = .29;
    /** How far those rims hang back, as a share of the size, and how much more than others such bunches face the sky. */
    private static final double FLAT = .06, LEVEL = .5;

    /** How much larger the flat pictures of {@link Detail#DISTANT} are, for the sprays at the sides that they lack. */
    private static final double ALONE = 1.15;

    /** Wood that has leaves about it from a share of its length on: as many metres to its side at its foot, and less at its end. */
    private record Part(Limb wood, double from, double wide, double rise) { }

    /** @param value 1 on the wood, 0 as far from it as leaves reach; {@code y} how high they are there */
    private record Spot(double value, double y) { }

    private final Growth     growth;
    private final Cell       cell;
    private final int        seed;
    private final List<Part> parts = new ArrayList<>();
    private double x0 = 1e9, x1 = -1e9, z0 = 1e9, z1 = -1e9;
    private V sum = new V(0, 0, 0);
    private int points;

    Cloud(Limb limb, Growth growth, Cell cell, int seed) {
        this.growth = growth;
        this.cell   = cell;
        this.seed   = seed;
        add(new Part(limb, .55, 1.6, .5));
    }

    void bough(Limb bough) {
        double length = bough.length();
        add(new Part(bough, .30, .34 * length + .5, (.10 - .30 * growth.hang) * length));
    }

    private void add(Part part) {
        parts.add(part);
        for (double s = part.from; s <= 1.001; s += .1) {
            V p = part.wood.point(s);
            x0 = Math.min(x0, p.x() - part.wide);
            x1 = Math.max(x1, p.x() + part.wide);
            z0 = Math.min(z0, p.z() - part.wide);
            z1 = Math.max(z1, p.z() + part.wide);
            sum = sum.plus(p);
            points++;
        }
    }

    V middle() { return sum.times(1.0 / points); }

    private Spot spot(double x, double z) {
        if (x < x0 || x > x1 || z < z0 || z > z1) return new Spot(0, middle().y());
        double best = 0, weight = 0, y = 0;
        for (Part part : parts) {
            for (double s = part.from; s <= 1.001; s += .116) {
                V      p = part.wood.point(s);
                double v = 1 - Math.hypot(p.x() - x, p.z() - z) / (part.wide * (1.1 - .5 * s));
                if (v <= 0) continue;
                best    = Math.max(best, v);
                weight += v * v;
                y      += v * v * (p.y() + part.rise);
            }
        }
        return new Spot(best, weight == 0 ? middle().y() : y / weight);
    }

    /** Whether there are leaves. */
    private boolean leafy(double x, double z, double value) {
        return value > 0 && value + .45 * Cell.noise(cell.x() + x, cell.z() + z, 90, 3, seed) > .14;
    }

    /** How open to the sky a place is under the clouds of the tree. */
    private double open(V at, List<Cloud> all) {
        double over = .12;
        for (Cloud other : all) {
            if (other == this) continue;
            Spot spot = other.spot(at.x(), at.z());
            if (spot.y > at.y() + .6) over += Math.min(1, 2 * spot.value);
        }
        return .38 + .62 * Math.exp(-1.4 * over);
    }

    private V root() { return middle().plus(V.UP, -2.6 * growth.reach()); }

    // ---- Bunches ----------------------------------------------------------

    /**
     * @param flat   takes them for {@link Detail#FURTHEST}, instead of the mesh
     * @param size   metres across one
     * @param detail beyond {@link Detail#MIDDLE} they are fewer, larger and flatter
     */
    void bunches(TreeMesh mesh, Bunches flat, Spray spray, double size, double tone, List<Cloud> all, Detail detail) {
        boolean far = detail != Detail.MIDDLE;
        if (far) size *= 1.75;
        double step = .72 * size / Math.sqrt(growth.dense);
        V      root = root();
        int    number = 0;
        for (Part part : parts) {
            double length = part.wood.length();
            int    along  = Math.max(1, (int) Math.round(length * (1 - part.from) / step)), across = Math.max(1, (int) Math.round(1.7 * part.wide / step));
            for (int i = 0; i <= along; i++) {
                double s = Math.min(1, part.from + (1 - part.from) * (i + .4 * chance(number, i, 0)) / along);
                V      p = part.wood.point(s), side = part.wood.direction(s).cross(V.UP);
                side = side.length() < .2 ? V.towards(number, 0) : side.unit();
                for (int j = 0; j < across; j++) {
                    int    which = 64 * number + 8 * i + j;
                    double off = part.wide * (1.1 - .5 * s) * (far ? .6 : .85) * ((2 * j + 1.0) / across - 1 + .5 / across * chance(which, 0, 1));
                    V      at  = p.plus(side, off).plus(V.UP, part.rise + .25 * size * chance(which, 0, 2));
                    if (!leafy(at.x(), at.z(), 1 - Math.abs(off) / part.wide) || cell.inside(at.x(), at.z()) < (far ? .22 : .30) * size) continue;
                    bunch(mesh, flat, spray, at, size, new Leaves.Lit(root, open(at, all), tone + .4 * chance(which, 0, 3)), which, detail);
                }
            }
            number++;
        }
    }

    private void bunch(TreeMesh mesh, Bunches flat, Spray spray, V at, double size, Leaves.Lit lit, int which, Detail detail) {
        boolean far = detail != Detail.MIDDLE;
        V out    = at.minus(lit.middle()).unit();
        V chance = new V(chance(which, 0, 4), chance(which, 0, 5), chance(which, 0, 6));
        // Large ones lie flatter, or each would show as a cone.
        V facing = far ? out.plus(V.UP, growth.skyward + LEVEL).plus(chance, .3) : out.plus(V.UP, growth.skyward).plus(chance, .35);
        int round = LeafRecipe.layer(spray, LeafRecipe.Sort.ROUND);
        if (detail == Detail.FURTHEST) {
            flat.add(at, facing.unit(), chance, ALONE * size, lit);
            return;
        }
        if (detail == Detail.DISTANT) {
            Leaves.card(mesh, round, at, facing.unit(), chance, ALONE * size, lit, PALE);
            return;
        }
        Leaves.dome(mesh, round, at, facing.unit(), chance, size, lit, 2, far ? FLAT : Leaves.BULGE, far ? RIM : 0);
        // to the sides, for an outline of leaves
        double turn = Math.PI * chance(which, 0, 7);
        for (int k = 0; k < 2; k++) {
            V way = V.towards(turn + Math.PI * k, .15).plus(out, .5).unit();
            Leaves.frond(mesh, LeafRecipe.layer(spray, LeafRecipe.Sort.END), at.plus(way, -.2 * size), way, V.UP.plus(chance, .6), (far ? .75 : .9) * size, .6, .10, lit, far ? 1 : 2);
        }
        if (growth.strands == 0) return;
        double length = Math.min(growth.strands * (.65 + .3 * chance(which, 0, 8)), at.y() - 2.5);
        for (double down = 0; down < length; down += (far ? 1.9 : .95) * Species.SPRAY) {
            Leaves.frond(mesh, LeafRecipe.layer(spray, LeafRecipe.Sort.SPRAY), at.plus(V.UP, -down), new V(.2 * Math.cos(turn + down), -1, .2 * Math.sin(turn + down)),
                    V.towards(turn + 2.4 * down, 0), (far ? 2.8 : 1.6) * Species.SPRAY, .15, .12, lit, far ? 1 : 2);
        }
    }

    private double chance(int i, int j, int which) { return 2 * Noise.unit(i, j, seed + which) - 1; }
}
