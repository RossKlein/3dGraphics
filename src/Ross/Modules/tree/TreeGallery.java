package Ross.Modules.tree;

import java.util.List;
import java.util.SplittableRandom;

/**
 * What the tree gallery shows: whole trees along an avenue, every two larger than the two before; and at its start every bark round a pole, and before it on the ground tiles with the leaves
 * that go with it, as a single spray, a round bunch and the end of a branch, all at their true size.
 */
public final class TreeGallery {

    /** Which leaves a bark is shown with. */
    public record Pair(Bark bark, Spray spray) {
        /** Number and names, as in the pictures of the textures. */
        public String title() {
            return "B" + bark.number + " " + bark.title + ", leaves L" + (spray.ordinal() + 1) + " " + spray.title;
        }
    }

    public static final List<Pair> PAIRS = List.of(
            new Pair(Bark.CEDAR, Spray.RAIN_TREE), new Pair(Bark.RAINBOW, Spray.MANGO),
            new Pair(Bark.STRINGY, Spray.MAHOGANY), new Pair(Bark.BUTTRESS, Spray.KAPOK),
            new Pair(Bark.PATCHWORK, Spray.FIG), new Pair(Bark.PALM, Spray.CECROPIA),
            new Pair(Bark.FROND_STUBS, Spray.PALM), new Pair(Bark.PEELING, Spray.HEART));

    /** A whole tree and where it stands. */
    public record Standing(Growth growth, long seed, double x, double z) { }

    /** Two of each of five sizes, left and right of the avenue. */
    public static final List<Standing> TREES = List.of(
            new Standing(new Growth( .35,  .85, .36, 1.6), 21,  -8,  -18),
            new Standing(new Growth( .38, 1.15, .28, 2.4), 22,   8,  -18),
            new Standing(new Growth( .65,  .85, .46, 1.0), 23, -13,  -38),
            new Standing(new Growth( .68, 1.20, .34, 1.9), 24,  13,  -38),
            new Standing(new Growth(1.00, 1.00, 12 / Growth.TRUNK, 1), 7, -19, -68),
            new Standing(new Growth(1.05, 1.20, .52, 1.7), 25,  19,  -68),
            new Standing(new Growth(1.40,  .90, .44, 1.2), 26, -26, -108),
            new Standing(new Growth(1.45, 1.15, .56,  .7), 27,  26, -108),
            new Standing(new Growth(1.85, 1.00, .60,  .6), 28, -34, -158),
            new Standing(new Growth(1.95, 1.12, .50, 1.1), 29,  34, -158));

    /** A tree of the forest: its habit and its seed say all of it but where it stands. */
    public record Planted(Habit habit, long seed, double x, double z) { }

    /** A small forest of one tree of every habit, on the other side of the poles from the avenue. */
    public static final List<Planted> FOREST = List.of(
            new Planted(Habit.SAPLING,    41,  -3,  50),
            new Planted(Habit.PAGODA,     42, -21,  56),
            new Planted(Habit.WEEPING,    43,  16,  56),
            new Planted(Habit.VASE,       44,  37,  63),
            new Planted(Habit.WINDSWEPT,  45, -40,  64),
            new Planted(Habit.TWISTED,    46,  -3,  69),
            new Planted(Habit.FORKED,     47,  22,  80),
            new Planted(Habit.CANDELABRA, 48, -23,  81),
            new Planted(Habit.ROUND,      49,  44,  88),
            new Planted(Habit.EMERGENT,   50,   2,  94),
            new Planted(Habit.LEANING,    51, -43,  92),
            new Planted(Habit.OLD_GIANT,  52, -21, 108),
            new Planted(Habit.TWIN,       53,  26, 109),
            new Planted(Habit.COLUMN,     54,   8, 117),
            new Planted(Habit.PARASOL,    55, -46, 120),
            new Planted(Habit.UMBRELLA,   56,  -6, 135),
            new Planted(Habit.ANCIENT,    57,  85, 125));

    /** A palm and where it stands. */
    public record PlantedPalm(Palm palm, long seed, double x, double z) { }

    /** At the right of the poles, as one comes in: coconut palms, and before them cane palms, first a row that closes like the edge of a jungle, then single ones. */
    public static final List<PlantedPalm> PALMS = List.of(
            new PlantedPalm(Palm.COCONUT, 81,  66,  -4),
            new PlantedPalm(Palm.COCONUT, 82,  88, -20),
            new PlantedPalm(Palm.COCONUT, 83,  94,   8),
            new PlantedPalm(Palm.COCONUT, 84, 116,  -8),
            new PlantedPalm(Palm.COCONUT, 85, 122,  20),
            new PlantedPalm(Palm.CANE,    91,  56,  26),
            new PlantedPalm(Palm.CANE,    92,  62,  29),
            new PlantedPalm(Palm.CANE,    93,  69,  27),
            new PlantedPalm(Palm.CANE,    94,  75,  31),
            new PlantedPalm(Palm.CANE,    95,  82,  28),
            new PlantedPalm(Palm.CANE,    96,  88,  31),
            new PlantedPalm(Palm.CANE,    97,  47,  12),
            new PlantedPalm(Palm.CANE,    98,  51, -16));

    /** A tree of the grove. @param radius metres that its crown lays claim to about it */
    public record Neighbour(Habit habit, long seed, double x, double z, double radius) { }

    /** Behind the forest, trees that stand so close that their crowns make room for each other. */
    public static final List<Neighbour> GROVE = List.of(
            new Neighbour(Habit.PAGODA,     61, -17, 200, 11),
            new Neighbour(Habit.WEEPING,    62,   1, 199,  8),
            new Neighbour(Habit.ROUND,      63,  16, 201,  9),
            new Neighbour(Habit.VASE,       64, -25, 216, 10),
            new Neighbour(Habit.VASE,       65,  -8, 215, 10),
            new Neighbour(Habit.CANDELABRA, 66,   9, 214, 10),
            new Neighbour(Habit.VASE,       67,  26, 216, 10),
            new Neighbour(Habit.TWIN,       68, -16, 230, 10),
            new Neighbour(Habit.VASE,       69,   1, 230, 10),
            new Neighbour(Habit.VASE,       70,  18, 231, 10),
            new Neighbour(Habit.CANDELABRA, 71,  -8, 245, 10),
            new Neighbour(Habit.TWIN,       72,  10, 246, 10));

    /** The part of the canopy that belongs to a tree of the grove. */
    public static Cell cell(int neighbour) {
        return new Cell(GROVE.stream().map(one -> new Cell.Crown(one.x, one.z, one.radius)).toList(), neighbour);
    }

    /** Metres between two poles. */
    private static final double APART = 9;
    private static final double RADIUS = .6, HEIGHT = 7;
    private static final double THICK = .06;
    private static final double GROUND = 600;

    private TreeGallery() { }

    /** Metres from the middle of the row to a pole. */
    public static float place(int pair) { return (float) ((pair - (PAIRS.size() - 1) / 2.0) * APART); }

    public static TreeMesh pole(int pair) {
        double x = place(pair);
        int    n = 28;
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            at[i] = new V(x, HEIGHT * i / n, 0);
            radius[i] = RADIUS;
        }
        TreeMesh mesh = new TreeMesh();
        new Limb(at, radius).mesh(mesh, 48, 1.37 * pair, 0, 0, 0);
        // a lid
        int middle = mesh.vertex(new V(x, HEIGHT, 0), V.UP, 0, 0, 0, 0, 1), sides = 48;
        for (int k = 0; k <= sides; k++) {
            double a = 2 * Math.PI * k / sides, px = RADIUS * Math.cos(a), pz = RADIUS * Math.sin(a);
            mesh.vertex(new V(x + px, HEIGHT, pz), V.UP, px, pz, 0, 0, 1);
            if (k > 0) mesh.triangle(middle, middle + k, middle + k + 1);
        }
        return mesh;
    }

    /** The tiles of all pairs. */
    public static TreeMesh tiles() {
        TreeMesh mesh = new TreeMesh();
        for (int i = 0; i < PAIRS.size(); i++) {
            double z = 1.8;
            for (LeafRecipe.Sort sort : LeafRecipe.Sort.values()) {
                double size = LeafRecipe.metres(PAIRS.get(i).spray(), sort);
                box(mesh, new V(place(i), 0, z + size / 2), size + .1);
                z += size + .5;
            }
        }
        return mesh;
    }

    /** The leaves on the tiles, and some sprays loose on the ground beside them. */
    public static TreeMesh leaves() {
        TreeMesh         mesh   = new TreeMesh();
        SplittableRandom random = new SplittableRandom(5);
        for (int i = 0; i < PAIRS.size(); i++) {
            Spray  spray = PAIRS.get(i).spray();
            double z = 1.8;
            for (LeafRecipe.Sort sort : LeafRecipe.Sort.values()) {
                double size = LeafRecipe.metres(spray, sort);
                Leaves.flat(mesh, LeafRecipe.layer(spray, sort), new V(place(i), THICK + .02, z + size / 2), -Math.PI / 2, size, 0);
                z += size + .5;
            }
            for (int k = 0; k < 9; k++) {
                double side = k % 2 == 0 ? 1 : -1;
                V      at   = new V(place(i) + side * random.nextDouble(2.3, 3.6), .015 + .002 * k, random.nextDouble(-1, 7));
                Leaves.flat(mesh, LeafRecipe.layer(spray, LeafRecipe.Sort.SPRAY), at, random.nextDouble(2 * Math.PI), spray.metres, 0);
            }
        }
        return mesh;
    }

    public static TreeMesh ground() {
        TreeMesh mesh = new TreeMesh();
        square(mesh, new V(0, 0, 0), new V(GROUND, 0, 0), new V(0, 0, GROUND), V.UP);
        return mesh;
    }

    private static void box(TreeMesh mesh, V middle, double size) {
        double h = size / 2;
        square(mesh, middle.plus(V.UP, THICK), new V(h, 0, 0), new V(0, 0, h), V.UP);
        for (int k = 0; k < 4; k++) {
            V out = V.towards(k * Math.PI / 2, 0), side = out.cross(V.UP);
            square(mesh, middle.plus(out, h).plus(V.UP, THICK / 2), side.times(h), V.UP.times(THICK / 2), out);
        }
    }

    private static void square(TreeMesh mesh, V middle, V half, V other, V normal) {
        int first = mesh.vertexCount();
        for (int j = -1; j <= 1; j += 2) {
            for (int i = -1; i <= 1; i += 2) mesh.vertex(middle.plus(half, i).plus(other, j), normal, 0, 0, 0, 0, 1);
        }
        mesh.quad(first, 2);
    }
}