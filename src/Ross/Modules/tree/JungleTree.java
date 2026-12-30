package Ross.Modules.tree;

import Ross.Modules.texture.Noise;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * A tree of the jungle, put together from a {@link Trunk} and some twenty branches: a tall bare column on buttresses, limbs
 * that rise and then level out, and on each a flat cloud of leaves, with ferns in the forks and lianas between. All of
 * it follows from the seed and the {@link Growth}.
 *
 * <p>Branches are set one after another. For each, many ways round the trunk are tried and the one is taken that stays
 * clearest of those before.
 */
public final class JungleTree {

    private static final int    TRIED = 40;
    /** Vertices from which another mesh is begun. */
    private static final int    FULL = 40_000;
    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));

    /** The end of a twig, where leaves are. */
    private record Tip(V at, V way) { }

    /**
     * Wood with the tree's own bark, lianas, leaves, and the fallen ones, which lie on level ground; each short enough for
     * 16-bit indices.
     */
    public final List<TreeMesh> wood = new ArrayList<>(), lianas = new ArrayList<>(), leaves = new ArrayList<>(), litter = new ArrayList<>();

    /** In a grove every limb has dice of its own, or leaving out twigs would change all that comes after them. */
    private SplittableRandom random;
    private final long       seed;
    /** What it must keep to, or null for a tree that stands alone. */
    private final Cell       cell;
    private final Detail     detail;
    /** By limb as {@link #tips} are, but for {@link Detail#NEAR}. */
    private final List<Cloud> clouds = new ArrayList<>();
    private final Spray      spray;
    private final Growth     growth;
    private final Trunk      trunk;
    private final List<Limb> limbs = new ArrayList<>();
    private final List<List<Tip>> tips = new ArrayList<>();
    /** How many of the limbs, the first ones, are what the trunk goes on as; and which others are broken off. */
    private int stems;
    private final Set<Limb> broken = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * @param spray the leaves it has
     * @param x     where it stands, as is {@code z}
     */
    public JungleTree(Spray spray, Growth growth, long seed, double x, double z) {
        this(spray, growth, seed, x, z, null, Detail.NEAR);
    }

    /** One of a grove, whose crown keeps to its cell. */
    public JungleTree(Spray spray, Growth growth, long seed, Cell cell, Detail detail) {
        this(spray, growth, seed, cell.x(), cell.z(), cell, detail);
    }

    /** Steps from the ridge of a buttress to the hollow, how much further apart the rings of the trunk are, every which point of a limb and its sides. */
    private static final int    SOLID_HALF = 3, SOLID_HIGHER = 5, SOLID_EVERY = 4, SOLID_SIDES = 7;
    /** Metres of radius below which wood gives way. */
    private static final double SOLID_FROM = .07;

    /** Only what would stop something that flies into it, trunk and limbs, in the same places as those of any {@link Detail}; as one mesh. */
    static TreeMesh solid(Spray spray, Growth growth, long seed, Cell cell) {
        JungleTree tree = new JungleTree(spray, growth, seed, cell.x(), cell.z(), cell, null);
        return tree.wood.get(0);
    }

    /** Of a limb that something is to be put on: metres of its radius at least, how much it may rise or fall to a metre of its length, and metres between two places. */
    private static final double STURDY = .10, LEVEL = .5, APART = .5;

    /** Places on top of those limbs that are about level and not too thin, in the same tree. */
    static List<Perch> perches(Spray spray, Growth growth, long seed, Cell cell) {
        JungleTree  tree = new JungleTree(spray, growth, seed, cell.x(), cell.z(), cell, null);
        List<Perch> out  = new ArrayList<>();
        for (Limb limb : tree.limbs) {
            if (tree.broken.contains(limb)) continue;
            int steps = (int) Math.max(4, limb.length() / APART);
            for (int i = 1; i < steps; i++) {
                double t = i / (double) steps, r = limb.radius(t), rise = limb.direction(t).y();
                if (r < STURDY || Math.abs(rise) > LEVEL) continue;
                out.add(new Perch(limb.point(t).plus(V.UP, r / Math.sqrt(1 - rise * rise)), r));
            }
        }
        return out;
    }

    /** @param detail null for {@link #solid} */
    private JungleTree(Spray spray, Growth growth, long seed, double x, double z, Cell cell, Detail detail) {
        this.seed   = seed;
        this.cell   = cell;
        this.detail = detail;
        this.spray  = spray;
        this.growth = growth;
        this.random = new SplittableRandom(seed);
        this.trunk  = new Trunk(growth, random.split());
        TreeMesh column = new TreeMesh();
        if (detail == null) {
            trunk.mesh(column, SOLID_HALF, SOLID_HIGHER);
            // a trunk faces inwards, unlike limbs: one could fly into it, and not out again
            column.turnOver();
            wood.add(column);
            place();
            for (int i = 0; i < limbs.size(); i++) {
                Limb   limb = limbs.get(i);
                double tail = growth.young() + 5 * limb.radius()[0], h = limb.at()[0].y();
                Limb   whole = i < stems ? limb : limb.tailed(beside(limb, h - tail, 1.05), beside(limb, h - .45 * tail, .85));
                int    end = whole.at().length;
                while (end > 2 && whole.radius()[end - 1] < SOLID_FROM) end--;
                new Limb(Arrays.copyOf(whole.at(), end), Arrays.copyOf(whole.radius(), end)).coarse(SOLID_EVERY).mesh(column, SOLID_SIDES, 0, 0, 0, 0);
            }
            column.move(x, z);
            return;
        }
        if (detail == Detail.NEAR) trunk.mesh(column);
        else if (detail == Detail.DISTANT) trunk.mesh(column, 1, 25);
        else if (detail == Detail.FURTHEST) trunk.mesh(column, 1, 60);
        else trunk.mesh(column, detail == Detail.MIDDLE ? 4 : 2, detail == Detail.MIDDLE ? 4 : 9);
        wood.add(column);

        place();
        for (int i = 0; i < limbs.size(); i++) {
            if (cell != null) random = dice(i);
            branch(limbs.get(i));
        }
        if (detail == Detail.NEAR) {
            roots();
            lianas();
            foliage();
            ferns();
        } else {
            clouds();
        }
        if (growth.vines > 0 && detail.ordinal() <= Detail.FAR.ordinal()) vines();
        for (List<TreeMesh> meshes : List.of(wood, lianas, leaves, litter)) for (TreeMesh mesh : meshes) mesh.move(x, z);
    }

    private SplittableRandom dice(int which) { return new SplittableRandom(seed * 1_000_003 + which); }

    /** A length cut to what the cell has room for, metres; {@code up} radians up from level. */
    private double fitted(V from, double azimuth, double up, double length) {
        if (cell == null) return length;
        double level = Math.max(.15, Math.cos(up));
        return Math.max(.5, Math.min(length, cell.free(from, azimuth, length * level + .5) / level));
    }

    private double range(double from, double to) { return random.nextDouble(from, to); }

    private double either() { return random.nextBoolean() ? 1 : -1; }

    // ---- Placing the branches ---------------------------------------------

    private void place() {
        // the trunk itself goes on as the topmost
        double high = trunk.height, top = trunk.core(high), lowest = growth.lowest(), highest = high - growth.size;
        int    branches = growth.branches();
        V      way = trunk.axis(high).minus(trunk.axis(high - 1)).unit();
        double azimuth = Math.atan2(way.z(), way.x());
        stems = growth.stems;
        if (stems == 1) {
            limbs.add(grown(trunk.axis(high - .3), azimuth, Math.asin(way.y()), growth.steep, growth.steep + .15,
                    fitted(trunk.axis(high), azimuth, growth.steep, growth.onward()), top * 1.02));
        } else {
            double first = range(0, 2 * Math.PI);
            for (int i = 0; i < stems; i++) {
                double a = first + 2 * Math.PI * i / stems + range(-.25, .25);
                double steep = growth.steep + range(-.12, .12), length = growth.onward() * range(.85, 1.1);
                limbs.add(grown(trunk.axis(high - .3).plus(V.towards(a, 0), .30 * top), a, 1.3, steep, 1.3,
                        fitted(trunk.axis(high), a, steep, length), top * range(.68, .82)));
            }
        }
        if (growth.broken > 0) limbs.set(0, snapped(limbs.get(0), range(.35, .55)));

        for (int i = 1; i < branches; i++) {
            double q = (i - 1) / Math.max(1, branches - 2.0);
            if (growth.storeys > 1) q = Math.floor(q * .999 * growth.storeys) / (growth.storeys - 1);
            double h = lowest + (highest - lowest) * Math.pow(q, .9) + range(-.3, .3) * growth.young();
            Limb   best = null;
            double most = -1e9;
            for (int k = 0; k < TRIED; k++) {
                double round  = GOLDEN * i + range(-1.6, 1.6) * (1 + growth.sided), towards = growth.sided * Math.cos(round - trunk.lean);
                double length = growth.crown() * (growth.low + (growth.high - growth.low) * q) * range(.82, 1.1)
                        * (1 + growth.belly * Math.sin(Math.PI * q)) * (1 + .45 * towards);
                double level  = growth.lowUp + (growth.highUp - growth.lowUp) * q + range(-.08, .10);
                // the upper ones make for the border, so that the cell is filled
                if (cell != null) length = fitted(trunk.axis(h), round, level, length * (1 + .35 * q)) * .95;
                double thick  = Math.min(.62 * trunk.core(h), (.031 * length + .03) * growth.stout);
                V      from   = trunk.axis(h).plus(V.towards(round, 0), trunk.core(h) - .75 * thick);
                Limb   limb   = grown(from, round, growth.start, level, level + growth.turnUp, length, thick);
                double score  = clearance(limb) + range(0, .3) + 7 * towards * growth.reach();
                if (score > most) {
                    most = score;
                    best = limb;
                }
            }
            if (growth.broken > 0 && random.nextDouble() < growth.broken) best = snapped(best, range(.18, .5));
            limbs.add(best);
        }
    }

    /** What is left of a limb that broke off at a share of its length. */
    private Limb snapped(Limb limb, double t) {
        int      n = Math.max(3, (int) (t * limb.at().length));
        V[]      at = Arrays.copyOf(limb.at(), n + 2);
        double[] radius = Arrays.copyOf(limb.radius(), n + 2);
        V        way = limb.direction(t);
        double   r = radius[n - 1];
        at[n]     = at[n - 1].plus(way, .25 * r);
        at[n + 1] = at[n].plus(way, .9 * r).plus(V.UP, .5 * r);
        radius[n]     = .72 * r;
        radius[n + 1] = .03 * r;
        Limb left = new Limb(at, radius);
        broken.add(left);
        return left;
    }

    /** How well a branch stays away from the others: by metres between their crowns, and much worse if the wood is close. */
    private double clearance(Limb limb) {
        double least = 12 * growth.reach(), near = growth.young();
        for (Limb other : limbs) {
            double apart = limb.point(.8).minus(other.point(.8)).length();
            least = Math.min(least, apart);
            for (double s = .2; s <= 1; s += .1) {
                for (double t = .2; t <= 1; t += .1) {
                    double gap = limb.point(s).to(other.point(t)) - limb.radius(s) - other.radius(t);
                    if (gap < near) least = Math.min(least, -6 * (1 - gap / near));
                }
            }
        }
        return least;
    }

    // ---- Growing one ------------------------------------------------------

    /**
     * A limb that sets out at one steepness, comes to another and turns up at its end, wandering a little.
     *
     * @param start  radians up from level at its foot; {@code middle} and {@code end} the same further on
     * @param thick  its radius at the foot, metres
     */
    private Limb grown(V from, double azimuth, double start, double middle, double end, double length, double thick) {
        int      n = Math.max(5, (int) Math.round(length / Math.max(.16, Math.min(.42, length / 9))));
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        int      wander = random.nextInt();
        double   bends = Math.max(1, length / 2.2);
        at[0] = from;
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            radius[i] = thick * (.90 * Math.pow(1 - t, .85) + .10);
            if (i == n) break;
            double up = start + (middle - start) * Noise.smooth(0, .34f, (float) t) + (end - middle) * Noise.smooth(.55f, 1, (float) t);
            double a  = azimuth + .75 * growth.crooked * wander(t * bends, wander), e = up + .50 * growth.crooked * wander(t * bends, wander + 7);
            at[i + 1] = at[i].plus(V.towards(a, Math.max(-1.45, Math.min(1.5, e))), length / n);
        }
        return new Limb(at, radius);
    }

    /** Smooth chance along a line, about -1 to 1 and 0 at its start. */
    private static double wander(double x, int seed) {
        return Noise.fbm((float) (x / 64), .37f, 64, 1, 2, .5f, seed) * 1.6 * Math.min(1, x * 2);
    }

    /** What grows on a limb: side branches to its left and right by turns, twigs on those, and leaves at every end. */
    private void branch(Limb limb) {
        TreeMesh mesh = new TreeMesh();
        List<Tip> ends = new ArrayList<>();
        boolean  top = limbs.indexOf(limb) < stems;
        Cloud    cloud = detail == Detail.NEAR ? null : new Cloud(limb, growth, cell, 1000 + 20 * limbs.indexOf(limb) + (int) seed);
        if (top) {
            mesh(limb, mesh, 22, range(0, 4), 0, .16, random.nextInt());
            if (stems > 1 && limb == limbs.get(0) && detail != Detail.FURTHEST) crotch(mesh);
        } else {
            double h = limb.at()[0].y(), tail = growth.young() + 5 * limb.radius()[0];
            mesh(limb.tailed(beside(limb, h - tail, 1.05), beside(limb, h - .45 * tail, .85)),
                    mesh, 22, range(0, 4), tail, .12, random.nextInt());
        }
        if (broken.contains(limb)) {
            wood.add(mesh);
            return;
        }
        ends.add(new Tip(limb.point(1), limb.direction(1)));

        double length = limb.length(), side = either();
        int    count  = (int) Math.round((6 + length / 4) * growth.boughs * Math.sqrt(growth.young()));
        for (int k = 0; k < count; k++, side = -side) {
            double t = growth.naked + (.94 - growth.naked) * (k + range(-.25, .25)) / (count - 1.0);
            t = Math.max(growth.naked - .03, Math.min(.96, t));
            V      way = limb.direction(t);
            double a = Math.atan2(way.z(), way.x()) + (top ? GOLDEN * k * 2 : side * range(.65, 1.10));
            double l = length * growth.bough * (top ? .62 / .47 : 1) * (1.12 - .72 * t) * range(.85, 1.12);
            double up = range(.30, .60);
            double thick = limb.radius(t) * range(.46, .60);
            V      foot = limb.point(t), out = V.towards(a, up).square(way);
            l = fitted(foot, a, up, l);
            Limb   bough = grown(foot.plus(out, .45 * limb.radius(t)), a, up + .25, range(.05, .22) - .75 * growth.hang, .50 - 1.9 * growth.hang, l, thick);
            // back along the limb
            double back = Math.min(.12, 5 * limb.radius(t) / length);
            mesh(bough.tailed(limb.point(t - back).plus(out, .7 * limb.radius(t - back)), limb.point(t - .4 * back).plus(out, .5 * limb.radius(t))),
                    mesh, 10, range(0, 4), 5 * limb.radius(t), .10, random.nextInt());
            ends.add(new Tip(bough.point(1), bough.direction(1)));
            SplittableRandom mine = random;
            if (cell != null) random = mine.split();
            if (cloud == null) twigs(mesh, bough, ends);
            else cloud.bough(bough);
            random = mine;
        }
        if (cloud != null) {
            wood.add(mesh);
            clouds.add(cloud);
            return;
        }
        // the middle of the cloud, over the limb itself
        for (int k = 0; k < 5 * growth.young(); k++) {
            double t = range(.5, .98);
            Limb   twig = grown(limb.point(t), range(0, 2 * Math.PI), 1.25, .9, 1.1, range(.9, 1.7), Math.min(.035, limb.radius(t) * .5));
            twig.mesh(mesh, 6, range(0, 4), 0, 0, 0);
            ends.add(new Tip(twig.point(1), twig.direction(1)));
        }
        wood.add(mesh);
        tips.add(ends);
    }

    /** Its bark, as fine as is asked for: from afar without boughs. */
    private void mesh(Limb limb, TreeMesh mesh, int sides, double offset, double shaded, double uneven, int seed) {
        switch (detail) {
            case NEAR   -> limb.mesh(mesh, sides, offset, shaded, uneven, seed);
            case MIDDLE -> limb.coarse(3).mesh(mesh, sides > 10 ? 8 : 4, offset, shaded, 0, 0);
            case FAR    -> { if (sides > 10) limb.coarse(6).mesh(mesh, 5, offset, shaded, 0, 0); }
            case DISTANT -> { if (sides > 10) limb.coarse(12).mesh(mesh, 3, offset, shaded, 0, 0); }
            case FURTHEST -> { }
        }
    }

    /** Closes the end of the trunk where stems part. */
    private void crotch(TreeMesh mesh) {
        V        foot = trunk.axis(trunk.height - .1);
        double   r = trunk.core(trunk.height) * 1.06;
        V[]      at = new V[7];
        double[] radius = new double[7];
        for (int i = 0; i < 7; i++) {
            at[i]     = foot.plus(V.UP, 1.1 * r * Math.sin(i * Math.PI / 12));
            radius[i] = r * Math.max(.02, Math.cos(i * Math.PI / 12));
        }
        new Limb(at, radius).mesh(mesh, 22, range(0, 4), 0, 0, 0);
    }

    /** A point at the foot of a limb, at a height: from the trunk's middle towards it, that much of the limb's radius within. */
    private V beside(Limb limb, double h, double within) {
        V from = limb.at()[0].minus(trunk.axis(limb.at()[0].y()));
        return trunk.axis(h).plus(from.unit(), trunk.core(h) - within * limb.radius()[0] * .8);
    }

    private void twigs(TreeMesh mesh, Limb bough, List<Tip> ends) {
        double length = bough.length(), side = either();
        int    count  = Math.max(growth.young() < .5 ? 2 : 3, (int) Math.round(length * 1.15));
        for (int k = 0; k < count; k++, side = -side) {
            double t   = .34 + .60 * k / (count - 1.0);
            V      way = bough.direction(t);
            double a   = Math.atan2(way.z(), way.x()) + side * range(.6, 1.05);
            double l   = Math.max(.7, .42 * length * (1.1 - .6 * t)) * range(.8, 1.15);
            l = fitted(bough.point(t), a, .3, l);
            Limb   twig = grown(bough.point(t), a, .55 - .9 * growth.hang, range(.1, .45) - 1.5 * growth.hang, .7 - 2.1 * growth.hang, l, Math.max(.012, bough.radius(t) * .5));
            twig.mesh(mesh, 6, range(0, 4), 0, 0, 0);
            ends.add(new Tip(twig.point(1), twig.direction(1)));
        }
    }

    // ---- Leaves -----------------------------------------------------------

    /**
     * Of how many straight pieces the loose sprays round a bunch are, and the ends of branches. There are six of these to a bunch, so they
     * are most of the triangles of a near tree.
     */
    private static final int SPRAY_BENDS = 2, END_BENDS = 3;

    private void foliage() {
        List<Tip> all = new ArrayList<>();
        for (List<Tip> ends : tips) all.addAll(ends);
        int    round = LeafRecipe.layer(spray, LeafRecipe.Sort.ROUND), end = LeafRecipe.layer(spray, LeafRecipe.Sort.END);
        int    loose = LeafRecipe.layer(spray, LeafRecipe.Sort.SPRAY);
        double size  = Species.BUNCH * (.6 + .4 * growth.young()) * growth.leaf;
        for (int i = 0; i < tips.size(); i++) {
            List<Tip> ends = tips.get(i);
            if (ends.isEmpty()) continue;
            if (cell != null) random = dice(1000 + i);
            V middle = new V(0, 0, 0);
            for (Tip tip : ends) middle = middle.plus(tip.at(), 1.0 / ends.size());
            // well below the cloud, so that most of it is lit from above and only its rim from the side
            V        root = middle.plus(V.UP, -2.6 * growth.reach());
            double   tone = range(-.5, .7) + growth.tint;
            TreeMesh mesh = new TreeMesh();
            for (Tip tip : ends) {
                if (cell != null && cell.inside(tip.at().x(), tip.at().z()) < .30 * size) continue;
                if (growth.dense < 1 && random.nextDouble() > growth.dense) continue;
                Leaves.Lit lit = new Leaves.Lit(root, open(tip.at(), all), tone + range(-.4, .4));
                V out   = tip.at().minus(root).unit();
                V chance = new V(range(-1, 1), range(-1, 1), range(-1, 1));
                double s = size * range(.66, .98);
                Leaves.dome(mesh, round, tip.at().plus(out, .10 * size), out.plus(V.UP, growth.skyward).plus(chance, .35).unit(), chance, s, lit);
                // loose sprays round it, for an outline of leaves and not of bunches
                for (int k = 0; k < 4; k++) {
                    V to = out.plus(new V(range(-1, 1), range(-.7, .5), range(-1, 1)), 1.1).unit();
                    Leaves.frond(mesh, loose, tip.at().plus(to, .22 * s), to, V.UP.plus(chance, .3), Species.SPRAY * range(.85, 1.25),
                            range(.5, 1.2), .08, lit, SPRAY_BENDS);
                }
                if (growth.strands > 0) strands(mesh, tip.at(), lit);
                V way = tip.way().plus(out, .6).plus(chance, .3).unit();
                for (int k = 0; k < 2; k++) {
                    V face = V.UP.plus(way.cross(V.UP).unit(), k == 0 ? .75 : -.75);
                    Leaves.frond(mesh, end, tip.at().plus(way, -.30 * s), way.plus(way.cross(V.UP), k == 0 ? .3 : -.3), face,
                            s * range(.85, 1.05), range(.35, .8), .10, lit, END_BENDS);
                }
            }
            leaves.add(mesh);
        }
    }

    /** The leaves without twigs, of the same tones. */
    private void clouds() {
        double   size = Species.BUNCH * (.6 + .4 * growth.young()) * growth.leaf;
        TreeMesh mesh = new TreeMesh();
        Bunches  flat = new Bunches();
        for (int i = 0; i < clouds.size(); i++) {
            if (mesh.vertexCount() > FULL) {
                leaves.add(mesh);
                mesh = new TreeMesh();
            }
            random = dice(1000 + i);
            double tone = range(-.5, .7) + growth.tint;
            clouds.get(i).bunches(mesh, flat, spray, size, tone, clouds, detail);
        }
        flat.mesh(mesh, LeafRecipe.layer(spray, LeafRecipe.Sort.ROUND), Cloud.PALE);
        leaves.add(mesh);
    }

    /** Metres across a hanging strand. */
    private static final double STRAND = 1.15;

    /** Two that hang from the end of a twig, down to well above the ground. */
    private void strands(TreeMesh mesh, V from, Leaves.Lit lit) {
        for (int k = 0; k < 2; k++) {
            double length = Math.min(growth.strands * range(.35, 1), from.y() - 2.5), a = range(0, 2 * Math.PI);
            V      at = from.plus(new V(range(-.7, .7), 0, range(-.7, .7)), 1);
            Leaves.strand(mesh, LeafRecipe.layer(spray, LeafRecipe.Sort.STRAND), at, length, a, STRAND, (int) (a * 1000), lit);
        }
    }

    /** How open to the sky a place is, given everywhere that there are leaves. */
    private static double open(V at, List<Tip> all) {
        double over = 0;
        for (Tip tip : all) {
            V      to = tip.at().minus(at);
            double level = Math.hypot(to.x(), to.z());
            if (to.y() > .4 && level < 2.6) over += (1 - level / 2.6) * Math.min(1, to.y());
        }
        return .38 + .62 * Math.exp(-.24 * over);
    }

    // ---- Roots, lianas and what lives on the tree --------------------------

    private void roots() {
        TreeMesh mesh = new TreeMesh();
        double   foot = growth.foot();
        for (V from : trunk.roots(.12)) {
            double   a = Math.atan2(from.z(), from.x()), length = range(2.5, 5.5) * foot;
            int      n = 26, seed = random.nextInt();
            V[]      at = new V[n + 1];
            double[] radius = new double[n + 1];
            V        p = from.plus(V.towards(a, 0), -1.3 * foot);
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n;
                // thin at first too, or its cut end would show beside the buttress
                radius[i] = foot * (.27 * Math.pow(1 - t, .8) + .02) * (.05 + .95 * Noise.smooth(0, .25f, (float) t));
                // in and out of the ground
                at[i] = new V(p.x(), foot * (.03 - .13 * (1 - t) - .10 * t * t), p.z());
                p = p.plus(V.towards(a + .8 * wander(t * 2.2, seed), 0), length / n);
            }
            new Limb(at, radius).mesh(mesh, 12, range(0, 4), 0, .2, seed);
        }
        wood.add(mesh);
    }

    private void lianas() {
        // they are later than the tree
        if (growth.young() < .5) return;
        TreeMesh mesh = new TreeMesh();
        double   leap = 3.4 * growth.foot();
        // two that climb the trunk, winding about it
        for (int k = 0; k < 2; k++) {
            double a = range(0, 2 * Math.PI), turn = (k == 0 ? 1 : -1) * range(3.2, 4.6), top = range(20, 26) * growth.size, thick = (k == 0 ? .11 : .075) * growth.young();
            int    n = (int) (110 * Math.max(1, growth.size));
            V[]      at = new V[n + 1];
            double[] radius = new double[n + 1];
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n, h = top * t - .2;
                // clear of the buttresses, which it leaps
                V skin = trunk.surface(a + turn * t, Math.max(h, leap)), middle = trunk.axis(h), up = trunk.axis(Math.max(h, leap));
                V out = skin.minus(up);
                double wide = out.length() + .95 * thick + .9 * growth.foot() * Math.pow(Math.max(0, 1 - h / leap), 1.5);
                at[i] = middle.plus(out.unit(), wide);
                radius[i] = thick * (1 - .55 * t);
            }
            new Limb(at, radius).mesh(mesh, 10, range(0, 4), 0, .25, random.nextInt());
        }
        // some slung from limb to limb, some hanging to the ground
        int ropes = (int) Math.round(9 * growth.size * growth.lianas);
        int others = Math.min(9, limbs.size() - 1);
        for (int k = 0; k < ropes; k++) {
            if (mesh.vertexCount() > FULL) {
                lianas.add(mesh);
                mesh = new TreeMesh();
            }
            Limb one = limbs.get(1 + random.nextInt(others)), other = limbs.get(1 + random.nextInt(others));
            V    from = one.point(range(.25, .6));
            boolean hangs = k < .55 * ropes || one == other;
            V    to   = hangs ? new V(from.x() + range(-1.5, 1.5), -.1, from.z() + range(-1.5, 1.5)) : other.point(range(.3, .6));
            rope(mesh, from, to, hangs ? 0 : range(1.5, 4.5) * growth.young(), range(.022, .045), random.nextInt());
        }
        lianas.add(mesh);
    }

    /** Two strands wound about each other. */
    private void rope(TreeMesh mesh, V from, V to, double sag, double thick, int seed) {
        int    n    = (int) Math.max(40, from.to(to) * 4.5);
        double sway = Math.min(.35, .022 * from.to(to));
        for (int strand = 0; strand < 2; strand++) {
            V[]      at = new V[n + 1];
            double[] radius = new double[n + 1];
            for (int i = 0; i <= n; i++) {
                double t = i / (double) n, a = strand * Math.PI + from.to(to) * t * 2.2;
                double off = 1.1 * thick + .06 * Math.max(0, wander(t * 9 + 1, seed + 5));
                V p = from.plus(to.minus(from), t);
                at[i] = new V(p.x() + off * Math.cos(a) + sway * wander(t * 4, seed) * Math.sin(Math.PI * t),
                        p.y() - sag * 4 * t * (1 - t) + (sag > 0 ? off * Math.sin(a) : 0),
                        p.z() + off * Math.sin(a) + sway * wander(t * 4, seed + 3) * Math.sin(Math.PI * t));
                radius[i] = thick * (strand == 0 ? 1 : .7);
            }
            new Limb(at, radius).mesh(mesh, 7, range(0, 4), 0, .15, seed);
        }
    }

    /**
     * Vines with leaves: some hang from the limbs and others climb the trunk. From further off there are as many, with
     * fewer and larger sprays.
     */
    private void vines() {
        random = dice(5000);
        double      apart = detail == Detail.NEAR ? 1 : detail == Detail.MIDDLE ? 1.8 : 3.4, large = detail == Detail.NEAR ? 1.25 : detail == Detail.MIDDLE ? 1.7 : 2.4;
        int         steps = detail == Detail.NEAR ? 3 : detail == Detail.MIDDLE ? 2 : 1, layer = LeafRecipe.layer(Spray.HEART, LeafRecipe.Sort.SPRAY);
        double      metres = Spray.HEART.metres;
        TreeMesh    mesh = new TreeMesh(), rope = new TreeMesh();
        for (int k = 0; k < growth.vines; k++) {
            SplittableRandom all = random;
            random = all.split();
            Limb   limb = limbs.get(random.nextInt(limbs.size()));
            double t = range(.12, .95), a = range(0, 2 * Math.PI), sway = range(.15, .6), wave = range(.18, .35);
            V      from = limb.point(t).plus(V.UP, -.6 * limb.radius(t));
            // most are short, and a few come down to where one could reach them
            double length = Math.min(4 + 26 * Math.pow(random.nextDouble(), 1.7), from.y() - range(2, 7));
            Leaves.Lit lit = new Leaves.Lit(trunk.axis(from.y() - .5 * length), range(.55, .95), range(-.3, .7));
            if (length > 1) {
                int      n = Math.max(3, (int) (length / 1.2));
                V[]      at = new V[n + 1];
                double[] radius = new double[n + 1];
                for (int i = 0; i <= n; i++) {
                    at[i]     = hanging(from, length * i / n, a, sway, wave);
                    radius[i] = .035 * (1 - .7 * i / n);
                }
                if (detail != Detail.FAR) new Limb(at, radius).mesh(rope, detail == Detail.NEAR ? 5 : 3, 0, 0, 0, 0);
                for (double down = .2; down < length; down += .5 * metres * apart) {
                    double turn = a + GOLDEN * down / (.5 * metres), size = metres * large * (1.05 - .5 * down / length);
                    Leaves.frond(mesh, layer, hanging(from, down, a, sway, wave), new V(.45 * Math.cos(turn), -1, .45 * Math.sin(turn)),
                            V.towards(turn, .2), size, .35, .12, lit, steps);
                }
            }
            random = all;
        }
        // up the trunk in a few broad streaks that thin out
        double top = .95 * growth.lowest();
        for (int k = 0; k < growth.climbing / apart; k++) {
            int    streak = random.nextInt(5);
            double h = .5 + top * Math.pow(random.nextDouble(), 1.3) * (.5 + .125 * streak);
            double a = 2.4 * streak + .05 * h * (streak % 2 == 0 ? 1 : -1) + (range(-.5, .5) + range(-.5, .5)) * (1 - .6 * h / top);
            V      skin = trunk.surface(a, h), out = skin.minus(trunk.axis(h)).unit();
            V      way = new V(range(-.5, .5), range(-1, .4), range(-.5, .5)).plus(out, .45);
            Leaves.frond(mesh, layer, skin.plus(out, .04), way, out.plus(V.UP, .3), metres * large * range(.7, 1.15), .4, .10,
                    new Leaves.Lit(trunk.axis(h), range(.5, .9), range(-.4, .5)), steps);
        }
        leaves.add(mesh);
        lianas.add(rope);
    }

    /** Where a vine is so many metres below its upper end. */
    private static V hanging(V from, double down, double a, double sway, double wave) {
        double off = sway * Math.sin(wave * down * 2) * Math.min(1, down / 3);
        return new V(from.x() + off * Math.cos(a), from.y() - down, from.z() + off * Math.sin(a));
    }

    private void ferns() {
        TreeMesh mesh = new TreeMesh();
        double reach = Math.min(2, growth.reach());
        for (int k = 0; k < (growth.young() < .5 ? 0 : Math.round(9 * growth.size * growth.ferns)); k++) {
            Limb   limb = limbs.get(1 + random.nextInt(Math.min(13, limbs.size() - 1)));
            double t = range(.10, .30);
            rosette(mesh, Spray.PALM, limb.point(t).plus(V.UP, limb.radius(t) * .7), range(.8, 1.35), 11, .75);
        }
        // on the ground among the roots
        for (int k = 0; k < Math.round(16 * reach); k++) {
            double a = range(0, 2 * Math.PI), from = 3.4 * growth.foot() + .3 * (1 - growth.young()), r = range(from, Math.max(from + 2, 11 * reach));
            V      at = new V(r * Math.cos(a), 0, r * Math.sin(a));
            if (k % 3 == 0) rosette(mesh, Spray.PALM, at, range(1.0, 1.7), 10, .9);
            else rosette(mesh, k % 3 == 1 ? Spray.HEART : spray, at, range(.6, 1.1), 7, .8);
        }
        leaves.add(mesh);
        mesh = new TreeMesh();
        int fallen = LeafRecipe.layer(spray, LeafRecipe.Sort.SPRAY);
        for (int k = 0; k < Math.round(150 * reach * reach); k++) {
            double a = range(0, 2 * Math.PI), r = reach * (2 + 13 * Math.sqrt(random.nextDouble()));
            Leaves.flat(mesh, fallen, new V(r * Math.cos(a), .015 + .0004 * (k % 150), r * Math.sin(a)), range(0, 2 * Math.PI),
                    range(.5, .95), random.nextInt(3) == 0 ? .2 : 2);
        }
        litter.add(mesh);
    }

    /** Single sprays growing out from one point, the outer ones flatter. */
    private void rosette(TreeMesh mesh, Spray of, V at, double size, int count, double steep) {
        int        layer = LeafRecipe.layer(of, LeafRecipe.Sort.SPRAY);
        Leaves.Lit lit   = new Leaves.Lit(at.plus(V.UP, -.5 * size), .9, range(-.3, .4));
        for (int k = 0; k < count; k++) {
            double a = GOLDEN * k + range(-.2, .2), up = steep * (.45 + .9 * k / count);
            Leaves.frond(mesh, layer, at, V.towards(a, up), V.UP, size * range(.8, 1.1), 1.1 + .5 * range(0, 1), .06, lit);
        }
    }
}