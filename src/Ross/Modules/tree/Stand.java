package Ross.Modules.tree;

import Ross.Modules.texture.Noise;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * Trees that stand together on a square, one side of which goes on at the other, so that it can be laid out over any
 * ground; and the shapes that all of them share: each tree is a copy of one of those, turned, stretched and tinted. Kinds and
 * crowns are those of {@code docs/v4/forests.md}.
 *
 * <p>A shape cannot make room for its neighbours, as it has others wherever it is used. So each is grown among six made-up
 * ones, which keeps its crown to about its radius with a winding outline, and trees are set as far apart as those say.
 */
public final class Stand {

    /**
     * What there is of a habit.
     *
     * @param shapes how many
     * @param radius of the crown, metres
     * @param height metres, about
     */
    private record Kind(Habit habit, int shapes, double radius, double height) { }

    /** Where one is in here decides its seeds, so new ones go to the end and what is no longer planted stays with no shapes. */
    private static final List<Kind> KINDS = List.of(
            new Kind(Habit.EMERGENT,   3, 23.5, 95),
            new Kind(Habit.UMBRELLA,   3, 25.6, 70),
            new Kind(Habit.PAGODA,     3, 19.5, 48),
            new Kind(Habit.CANDELABRA, 3, 18.3, 50),
            new Kind(Habit.OLD_GIANT,  3, 16.3, 57),
            new Kind(Habit.VASE,       3, 16.1, 50),
            new Kind(Habit.TWIN,       3, 15.6, 55),
            new Kind(Habit.LEANING,    3, 15.6, 44),
            new Kind(Habit.TWISTED,    3, 12.3, 39),
            new Kind(Habit.COLUMN,     0, 11.1, 69),
            new Kind(Habit.ROUND,      3, 11.1, 36),
            new Kind(Habit.PARASOL,    2, 20.6, 36),
            new Kind(Habit.FORKED,     2, 14.8, 30),
            new Kind(Habit.WEEPING,    2, 11.8, 38),
            new Kind(Habit.SAPLING,    2,  6.3, 24),
            new Kind(Habit.ANCIENT,    3, 28.1, 71),
            // for palms the radius is less than they reach, as they stand close with their fronds between each other
            new Kind(Habit.COCONUT,    4,  5.5, 40),
            new Kind(Habit.CANE,       4,  3.6, 15));

    /**
     * What grows in a stand: habits and what part of its trees each is, which need not add up to anything. The ground is
     * divided into patches, and in each stands one habit, with a few odd ones between.
     */
    public static final class Mix {
        private final Map<Habit, Integer> parts = new EnumMap<>(Habit.class);
        private final Set<Habit>          odd   = EnumSet.noneOf(Habit.class);

        /** One that has patches of its own. */
        public Mix of(Habit habit, int part) {
            parts.put(habit, part);
            return this;
        }

        /** One that stands singly among all others. */
        public Mix odd(Habit habit, int part) {
            odd.add(habit);
            return of(habit, part);
        }
    }

    /** Trees to a hectare of old jungle, and which. */
    public static final double OLD_JUNGLE = 21;
    public static Mix oldJungle() {
        return new Mix().of(Habit.VASE, 36).of(Habit.TWIN, 26).of(Habit.ROUND, 19).of(Habit.UMBRELLA, 6)
                .odd(Habit.LEANING, 4).odd(Habit.EMERGENT, 3).odd(Habit.CANDELABRA, 2).odd(Habit.PAGODA, 2).odd(Habit.OLD_GIANT, 2);
    }
    /** Metres between two giants, at least if there is room. */
    private static final double GIANTS_APART = 50;

    /** Places tried for each tree, of which the best is taken. */
    private static final int    TRIED = 24;
    /** Room beyond this, as a share of what a tree needs, makes a place no better. Less even than without. */
    private static final double ENOUGH = 1.1;
    /** What a tree needs of the usual room beside one that is much higher or lower. */
    private static final double STOREYS = .65;
    /** Metres across a patch of one kind, by how many its border winds, and by how many trees stray over it. */
    private static final double PATCH = 150, WINDING = 45, STRAYING = 5;
    /** Into how many parts a side is divided to tell whose ground is whose. */
    private static final int    GROUND = 256;

    private static final double LOOKED_AT = 30;    // metres across the squares in which neighbours are found

    /** One of the shapes. */
    public record Shape(Habit habit, long seed, double radius, double height) {

        /** Grows it, standing at the origin. Coconut palms lean towards +x. */
        public TreeParts grow(Detail detail) {
            if (habit == Habit.COCONUT) return TreeParts.of(new PalmTree(Palm.COCONUT, seed, 0., detail));
            if (habit == Habit.CANE)    return TreeParts.of(new PalmTree(Palm.CANE, seed, null, detail));
            Cell       cell = cell();
            JungleTree tree = new JungleTree(Species.of(habit).spray, habit.roll(seed), seed, cell, detail);
            for (List<TreeMesh> meshes : List.of(tree.wood, tree.lianas, tree.leaves, tree.litter)) {
                for (TreeMesh mesh : meshes) mesh.move(-cell.x(), -cell.z());
            }
            return TreeParts.of(tree);
        }

        /** Trunk and limbs of that, as something to fly into, or null if its stems are too thin to stop anything. */
        public TreeMesh solid() {
            if (habit == Habit.COCONUT) return new PalmTree(Palm.COCONUT, seed, 0., Detail.MIDDLE).wood;
            if (habit == Habit.CANE)    return null;
            Cell     cell = cell();
            TreeMesh wood = JungleTree.solid(Species.of(habit).spray, habit.roll(seed), seed, cell);
            wood.move(-cell.x(), -cell.z());
            return wood;
        }

        /** Where something could be put on its limbs. None on a palm. */
        public List<Perch> perches() {
            if (habit == Habit.COCONUT || habit == Habit.CANE) return List.of();
            return JungleTree.perches(Species.of(habit).spray, habit.roll(seed), seed, cell());
        }

        private Cell cell() {
            SplittableRandom random = new SplittableRandom(seed);
            // Somewhere of its own, as the noise that bends its outline goes by the place.
            double x = random.nextDouble(-500, 500), z = random.nextDouble(-500, 500), first = random.nextDouble(Math.PI);
            // giants stand over the rest and need not make room
            double apart = 2 * radius * (habit == Habit.EMERGENT ? 1.3 : 1);
            List<Cell.Crown> crowns = new ArrayList<>();
            crowns.add(new Cell.Crown(x, z, radius));
            for (int k = 0; k < 6; k++) {
                double a = first + k * Math.PI / 3 + random.nextDouble(-.2, .2), far = apart * random.nextDouble(.95, 1.1);
                crowns.add(new Cell.Crown(x + far * Math.cos(a), z + far * Math.sin(a), radius));
            }
            return new Cell(crowns, 0);
        }
    }

    /**
     * One tree.
     *
     * @param shape which of {@link #SHAPES}
     * @param turn  radians about its trunk
     * @param wide  times the width of the shape, and {@code tall} times its height
     * @param tint  -1 dark and cool to 1 light and warm
     */
    public record Tree(int shape, float x, float z, float turn, float wide, float tall, float tint) { }

    /** A few of every kind, kind by kind. */
    public static final List<Shape> SHAPES = shapes();

    public final List<Tree> trees;

    /** Metres along a side of the square, whose middle is the origin. */
    public final double size;

    /** Which trees stand in each of {@link #CELLS} by as many parts of it. */
    private static final int CELLS = 64;
    private final int[][]    cells = new int[CELLS * CELLS][];

    /** @param perHectare how many trees */
    public Stand(long seed, double size, double perHectare, Mix mix) {
        this.size  = size;
        this.trees = List.copyOf(plant(new SplittableRandom(seed), size, perHectare, mix));
        List<List<Integer>> lists = new ArrayList<>();
        for (int i = 0; i < cells.length; i++) lists.add(new ArrayList<>());
        for (int i = 0; i < trees.size(); i++) lists.get(square(trees.get(i).z + size / 2, CELLS, size) * CELLS + square(trees.get(i).x + size / 2, CELLS, size)).add(i);
        for (int i = 0; i < cells.length; i++) cells[i] = lists.get(i).stream().mapToInt(Integer::intValue).toArray();
    }

    /** Is told of a tree: its number, which copy of the square it is in, and where. */
    public interface Visitor {
        void tree(int number, int copyX, int copyZ, double x, double z);
    }

    /** Goes through all trees in a rectangle of the plane that is covered with copies of the square. */
    public void within(double minX, double minZ, double maxX, double maxZ, Visitor visitor) {
        double wide = size / CELLS, half = size / 2;
        for (int j = (int) Math.floor((minZ + half) / wide); j * wide - half < maxZ; j++) {
            for (int i = (int) Math.floor((minX + half) / wide); i * wide - half < maxX; i++) {
                int copyX = Math.floorDiv(i, CELLS), copyZ = Math.floorDiv(j, CELLS);
                for (int number : cells[Math.floorMod(j, CELLS) * CELLS + Math.floorMod(i, CELLS)]) {
                    double x = trees.get(number).x + copyX * size, z = trees.get(number).z + copyZ * size;
                    if (x >= minX && x < maxX && z >= minZ && z < maxZ) visitor.tree(number, copyX, copyZ, x, z);
                }
            }
        }
    }

    /** Another shape of the same habit, by any number. */
    public static int other(int shape, int which) {
        for (int k = 0, first = 0; k < KINDS.size(); first += KINDS.get(k++).shapes) {
            int count = KINDS.get(k).shapes;
            if (shape < first + count) return first + Math.floorMod(which, count);
        }
        throw new IllegalArgumentException("No shape " + shape);
    }

    private static List<Shape> shapes() {
        List<Shape> out = new ArrayList<>();
        for (int k = 0; k < KINDS.size(); k++) {
            Kind kind = KINDS.get(k);
            for (int i = 0; i < kind.shapes; i++) out.add(new Shape(kind.habit, 100 + 10 * k + i, kind.radius, kind.height));
        }
        return out;
    }

    // ---- Planting ----------------------------------------------------------

    private record Planted(Kind kind, double x, double z) { }

    /** Kind after kind, giants first and then from wide to narrow, each tree at the best of some places. */
    private static List<Tree> plant(SplittableRandom random, double size, double perHectare, Mix mix) {
        int             wide = Math.max(1, (int) (size / LOOKED_AT));
        List<Planted>[] near = squares(wide * wide);
        List<Tree>      out  = new ArrayList<>();
        double          all  = perHectare * size * size / 10_000;
        int             parts = mix.parts.values().stream().mapToInt(Integer::intValue).sum();
        List<Kind>      kinds = new ArrayList<>(KINDS);
        kinds.removeIf(kind -> !mix.parts.containsKey(kind.habit));
        kinds.sort(Comparator.comparingDouble((Kind kind) -> kind.habit == Habit.EMERGENT ? -100 : -kind.radius));
        Map<Habit, int[]> ground = patches(random, size, kinds, mix);
        for (Kind kind : kinds) {
            int[] own = ground.get(kind.habit);
            int k = KINDS.indexOf(kind), first = KINDS.subList(0, k).stream().mapToInt(Kind::shapes).sum();
            for (int i = 0; i < Math.round(all * mix.parts.get(kind.habit) / parts); i++) {
                double best = -1e9, x = 0, z = 0;
                for (int t = 0; t < TRIED; t++) {
                    double tx = random.nextDouble(size), tz = random.nextDouble(size);
                    if (own != null) {
                        int part = own[random.nextInt(own.length)];
                        tx = around((part % GROUND + random.nextDouble()) * size / GROUND + STRAYING * random.nextGaussian(), size);
                        tz = around((part / GROUND + random.nextDouble()) * size / GROUND + STRAYING * random.nextGaussian(), size);
                    }
                    double score = room(kind, tx, tz, near, wide, size);
                    if (score > best) {
                        best = score;
                        x = tx;
                        z = tz;
                    }
                }
                near[square(z, wide, size) * wide + square(x, wide, size)].add(new Planted(kind, x, z));
                out.add(new Tree(first + random.nextInt(kind.shapes), (float) (x - size / 2), (float) (z - size / 2),
                        (float) random.nextDouble(2 * Math.PI), (float) random.nextDouble(.92, 1.08),
                        (float) random.nextDouble(.88, 1.12), (float) random.nextDouble(-.35, .35)));
            }
        }
        return out;
    }

    /**
     * Divides the square into patches and gives each to one kind, so that every kind has as much ground as its crowns need.
     *
     * @return the parts of the ground that are each habit's; none for those that stand singly
     */
    private static Map<Habit, int[]> patches(SplittableRandom random, double size, List<Kind> kinds, Mix mix) {
        int      side = Math.max(1, (int) Math.round(size / PATCH));
        double[] px = new double[side * side], pz = new double[side * side];
        for (int i = 0; i < px.length; i++) {
            px[i] = (i % side + random.nextDouble()) / side;
            pz[i] = (i / side + random.nextDouble()) / side;
        }
        int   winds = Math.max(1, side * 3 / 2), first = random.nextInt(1000);
        int[] patch = new int[GROUND * GROUND], large = new int[px.length];
        for (int at = 0; at < patch.length; at++) {
            float  u = (at % GROUND + .5f) / GROUND, v = (at / GROUND + .5f) / GROUND;
            double x = around(u + WINDING / size * Noise.fbm(u, v, winds, winds, 2, .5f, first), 1);
            double z = around(v + WINDING / size * Noise.fbm(u, v, winds, winds, 2, .5f, first + 50), 1);
            double least = 9;
            int    cx = square(x, side, 1), cz = square(z, side, 1);
            for (int n = 0; n < 25; n++) {
                int    i  = Math.floorMod(cz + n / 5 - 2, side) * side + Math.floorMod(cx + n % 5 - 2, side);
                double dx = Math.abs(x - px[i]), dz = Math.abs(z - pz[i]);
                double far = Math.hypot(Math.min(dx, 1 - dx), Math.min(dz, 1 - dz));
                if (far < least) {
                    least = far;
                    patch[at] = i;
                }
            }
            large[patch[at]]++;
        }

        List<Kind> owners = kinds.stream().filter(kind -> !mix.odd.contains(kind.habit)).toList();
        double[]   lacks  = owners.stream().mapToDouble(kind -> mix.parts.get(kind.habit) * kind.radius * kind.radius).toArray();
        double     all    = Arrays.stream(lacks).sum();
        for (int i = 0; i < lacks.length; i++) lacks[i] *= patch.length / all;
        // the largest patches first, so that the small ones even it out
        int[] owner = new int[px.length];
        for (int i : IntStream.range(0, px.length).boxed().sorted(Comparator.comparingInt(i -> -large[i])).toList()) {
            for (int o = 1; o < lacks.length; o++) if (lacks[o] > lacks[owner[i]]) owner[i] = o;
            lacks[owner[i]] -= large[i];
        }
        Map<Habit, int[]> out = new EnumMap<>(Habit.class);
        for (int o = 0; o < owners.size(); o++) {
            int   whose = o;
            int[] own   = IntStream.range(0, patch.length).filter(at -> owner[patch[at]] == whose).toArray();
            if (own.length > 0) out.put(owners.get(o).habit, own);
        }
        return out;
    }

    /** Where a place beyond one side comes in at the other. */
    private static double around(double at, double size) { return at - size * Math.floor(at / size); }

    /** The least distance to another tree, as a share of what the two need. One side of the square goes on at the other. */
    private static double room(Kind kind, double x, double z, List<Planted>[] near, int wide, double size) {
        int    reach = Math.min(wide / 2, 2), cx = square(x, wide, size), cz = square(z, wide, size);
        double least = ENOUGH;
        for (int j = -reach; j <= reach; j++) {
            for (int i = -reach; i <= reach; i++) {
                for (Planted other : near[Math.floorMod(cz + j, wide) * wide + Math.floorMod(cx + i, wide)]) {
                    double dx = Math.abs(x - other.x), dz = Math.abs(z - other.z);
                    double apart = Math.hypot(Math.min(dx, size - dx), Math.min(dz, size - dz));
                    least = Math.min(least, apart / needed(kind, other.kind));
                }
            }
        }
        return least;
    }

    private static double needed(Kind one, Kind other) {
        if (one.habit == Habit.EMERGENT && other.habit == Habit.EMERGENT) return GIANTS_APART;
        double higher = Math.max(one.height, other.height) / Math.min(one.height, other.height);
        return (one.radius + other.radius) * (higher > 1.35 ? STOREYS : 1);
    }

    private static int square(double at, int wide, double size) { return Math.min(wide - 1, (int) (at / size * wide)); }

    @SuppressWarnings("unchecked")
    private static List<Planted>[] squares(int count) {
        List<Planted>[] out = new List[count];
        for (int i = 0; i < count; i++) out[i] = new ArrayList<>();
        return out;
    }
}
