package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.scatter.Layer;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.world.terrain.region.Regions;
import Ross.Modules.world.terrain.surface.Surface;
import Ross.Modules.world.terrain.surface.SurfaceProbe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Decides where the rocks of a world lie. Goes over a grid of candidate spots, moved off it at random, and asks every
 * {@link RockRule} about each. A steep face has far more surface than the ground it covers on a map, so there a cell of
 * the grid gets more spots, one above the other.
 *
 * <p>A rock belongs to the square its middle lies in and is decided from its own spot alone, so squares can be made in
 * any order. The two smallest sizes only lie on shallow slopes. Any number of threads may use one at once. It keeps the
 * squares made last, as the trees ask about the same ones, see {@link RockCover}.
 */
public final class RockPlacer implements Scatter {

    /** How far beyond a square the ground is looked at, in metres. Regions must be present that far out. */
    public static final double MARGIN = 288;

    /** How far beyond a square points are asked about: the rest of {@link #MARGIN} is what the surface looks at. */
    private static final double SAMPLED = MARGIN - 48;
    /** Metres that bending onto the ground may take a plate beyond its own size. */
    private static final float BENT = PlateLie.FURTHEST + 5;
    /** Cells outside a square whose rocks can reach into it. */
    private static final int CELLS_OUT = 1;
    /** Metres between the points of the ground at most: wider, and the reach around a spot would leave what is sampled. */
    private static final double WIDEST_GRID = 9;
    /** The most spots that one cell of the grid gets on steep ground. */
    private static final int MOST_SPOTS = 4;

    /**
     * Squares that are kept. Trees ask about the large rocks of all the land up to 4 km away, which is some 900 squares. With fewer than that
     * the same ones are made again and again in flight, while other threads wait for them.
     */
    private static final int KEPT = 2048;

    /** A square, or null inside while nobody has finished it. */
    private static final class Kept { RockTile tile; }

    /** Those asked for last. */
    private final Map<SquareKey, Kept> kept = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<SquareKey, Kept> eldest) { return size() > KEPT; }
    };

    private final long        seed;
    private final Surface     surface;
    private final RockCatalog catalog;
    private final RockRule[]  rules;

    public RockPlacer(long seed, Surface surface, RockCatalog catalog, List<RockRule> rules) {
        this.seed    = seed;
        this.surface = surface;
        this.catalog = catalog;
        this.rules   = rules.toArray(RockRule[]::new);
    }

    @Override public String      name()   { return "rocks"; }
    @Override public List<Layer> layers() { return List.of(RockSize.values()); }
    @Override public double      margin() { return MARGIN; }

    /** Takes up to a few tens of milliseconds, unless it was asked for lately. */
    @Override
    public RockTile place(SquareKey which, Regions near, BooleanSupplier cancelled) {
        Kept one;
        synchronized (kept) { one = kept.computeIfAbsent(which, key -> new Kept()); }
        // whoever else wants the same one meanwhile waits for it
        synchronized (one) {
            if (one.tile == null) one.tile = lay(which, near, cancelled);
            return one.tile;
        }
    }

    private RockTile lay(SquareKey which, Regions near, BooleanSupplier cancelled) {
        RockSize size = (RockSize) which.layer();
        double minX = which.minX(), minZ = which.minZ(), maxX = minX + size.tile, maxZ = minZ + size.tile;
        double span = size.tile + 2 * SAMPLED;
        SurfaceProbe probe = surface.probe(near, minX - SAMPLED, minZ - SAMPLED, maxX + SAMPLED, maxZ + SAMPLED);
        Survey survey = Survey.of(probe, size, minX - SAMPLED, minZ - SAMPLED, span, cancelled);
        if (survey == null) return null;

        Spot spot = new Spot();
        spot.size = size;
        spot.seed = seed;
        spot.catalog = catalog;
        spot.ground = new Ground(probe, Math.max(1, Math.min(WIDEST_GRID, size.metres / 4)), minX - SAMPLED, minZ - SAMPLED, span);
        double quiet = 0;
        for (RockRule rule : rules) quiet = Math.max(quiet, rule.quiet(size));

        Packer packer = new Packer(which, seed,
                () -> new Ground(probe, PlateLie.GROUND, minX - SAMPLED, minZ - SAMPLED, span));
        List<PlacedRock> found = new ArrayList<>(2);
        double spacing = size.spacing;
        boolean small = size == RockSize.MEDIUM || size == RockSize.SMALL;
        // a spot lies less than one spacing from the middle of its cell
        long fromX = (long) Math.floor(minX / spacing) - 1, toX = (long) Math.floor(maxX / spacing) + 1;
        long fromZ = (long) Math.floor(minZ / spacing) - 1, toZ = (long) Math.floor(maxZ / spacing) + 1;
        for (long j = fromZ; j <= toZ; j++) {
            if (cancelled.getAsBoolean()) return null;
            for (long i = fromX; i <= toX; i++) {
                double cx = (i + 0.5) * spacing, cz = (j + 0.5) * spacing;
                if (cx < minX - spacing || cx >= maxX + spacing || cz < minZ - spacing || cz >= maxZ + spacing) {
                    continue;
                }
                long cell = Hash.of(seed, size.ordinal(), i, j);
                boolean busy = survey.busy(cx, cz);

                // downhill, and how many spots the surface there has room for
                double downX = 1, downZ = 0;
                int spots = 1;
                if (busy) {
                    spot.key = cell;
                    spot.moveTo(cx, cz);
                    double level = Math.sqrt(spot.nx * spot.nx + spot.nz * spot.nz);
                    if (level > 0.3) {
                        downX = spot.nx / level;
                        downZ = spot.nz / level;
                        spots = Math.min(MOST_SPOTS, (int) (1 / spot.ny + Hash.unit(Hash.mix(cell))));
                    }
                }

                for (int n = 0; n < spots; n++) {
                    spot.key = Hash.mix(cell + 1 + n);
                    if (!busy && spot.random(0) >= quiet) continue;
                    // spread evenly from the top of the cell to the bottom, and anyhow across
                    double along = ((n + 0.5 + 0.7 * (spot.random(60) - 0.5)) / spots - 0.5) * spacing;
                    double across = (spot.random(61) - 0.5) * 0.9 * spacing;
                    double x = cx + downX * along - downZ * across;
                    double z = cz + downZ * along + downX * across;
                    if (x < minX || x >= maxX || z < minZ || z >= maxZ) continue;

                    spot.moveTo(x, z);
                    // whatever the rule: scattered over a face, small rocks only make it restless
                    if (small && !spot.shallow()) continue;
                    boolean spring = spot.welling > SpringRule.POOL && spot.water < SpringRule.ITS_OWN;
                    for (RockRule rule : rules) if (!spring || rule instanceof SpringRule) rule.place(spot, found);
                    for (PlacedRock rock : found) packer.add(rock, spot);
                    found.clear();
                }
            }
        }
        for (RockRule rule : rules) {
            if (rule.celled(size) && !cells(which, rule, spot, survey, packer, cancelled)) return null;
        }
        return packer.tile();
    }

    /** What a rule lays by cells. False if cancelled. */
    private static boolean cells(SquareKey which, RockRule rule, Spot spot, Survey survey, Packer packer,
                                 BooleanSupplier cancelled) {
        RockSize size = (RockSize) which.layer();
        double spacing = rule.cellSpan(size);
        double minX = which.minX(), minZ = which.minZ(), maxX = minX + size.tile, maxZ = minZ + size.tile;
        List<PlacedRock> found = new ArrayList<>(2);
        spot.minX = minX;
        spot.minZ = minZ;
        spot.maxX = maxX;
        spot.maxZ = maxZ;
        long fromX = (long) Math.floor(minX / spacing) - CELLS_OUT, toX = (long) Math.floor(maxX / spacing) + CELLS_OUT;
        long fromZ = (long) Math.floor(minZ / spacing) - CELLS_OUT, toZ = (long) Math.floor(maxZ / spacing) + CELLS_OUT;
        for (long j = fromZ; j <= toZ; j++) {
            if (cancelled.getAsBoolean()) return false;
            for (long i = fromX; i <= toX; i++) {
                if (!survey.busy((i + 0.5) * spacing, (j + 0.5) * spacing)) continue;
                rule.cell(spot, i, j, found);
                for (PlacedRock rock : found) {
                    double[] up = Laying.rotate(rock.turn(), 0, Laying.rise(rock.kind()) * rock.scale(), 0);
                    double x = rock.x() + up[0], z = rock.z() + up[2];
                    if (x < minX || x >= maxX || z < minZ || z >= maxZ) continue;
                    // the ground that soil and foot are taken from is that under the middle
                    spot.moveTo(x, z);
                    packer.add(rock, spot);
                }
                found.clear();
            }
        }
        return true;
    }

    /**
     * A first, rough look at a square: which parts of it have a steep slope or the coast near. Elsewhere hardly anything
     * lies, and it need not be looked at closely.
     */
    private record Survey(boolean[] busy, double minX, double minZ, double block, int width) {

        /** Rise per metre between two points of the survey from which the ground counts as steep. */
        private static final double STEEP = 0.3;
        /** Metres from the coastline within which, and depth down to which, the coast counts. */
        private static final double COAST = 60, DEPTH = -24;

        static Survey of(SurfaceProbe probe, RockSize size, double minX, double minZ, double span,
                         BooleanSupplier cancelled) {
            double block = Math.max(8, Math.min(16, size.metres));
            // from a whole multiple of the block, so that neighbouring squares see the same ground
            double fromX = Math.floor(minX / block) * block, fromZ = Math.floor(minZ / block) * block;
            int width = (int) Math.ceil(span / block) + 1;
            float[] height = new float[width * width];
            boolean[] mark = new boolean[width * width];
            for (int j = 0, k = 0; j < width; j++) {
                if (cancelled.getAsBoolean()) return null;
                for (int i = 0; i < width; i++, k++) {
                    double x = fromX + i * block, z = fromZ + j * block;
                    // nothing is known beyond the probe's area, which is well outside the square
                    if (x < minX || z < minZ || x > minX + span || z > minZ + span) {
                        height[k] = Float.NaN;
                        continue;
                    }
                    probe.moveTo(x, z);
                    height[k] = (float) probe.height();
                    if ((Math.abs(probe.turn()) > RiverRule.BENDS || probe.welling() > SpringRule.POOL) && probe.water() < block) mark[k] = true;
                    if (Math.abs(probe.shore()) < COAST && height[k] > DEPTH) mark[k] = true;
                    // what falls off into the deep has no rocks
                    if (height[k] < DEPTH) continue;
                    if (i > 0 && Math.abs(height[k] - height[k - 1]) > STEEP * block) mark[k] = mark[k - 1] = true;
                    if (j > 0 && Math.abs(height[k] - height[k - width]) > STEEP * block) {
                        mark[k] = mark[k - width] = true;
                    }
                }
            }
            // rubble and rims reach a little way from the steep ground
            int reach = (int) Math.ceil(Spot.FOOT_REACH / block);
            boolean[] busy = new boolean[width * width];
            for (int j = 0; j < width; j++) {
                for (int i = 0; i < width; i++) {
                    if (!mark[j * width + i]) continue;
                    for (int z = Math.max(0, j - reach); z <= Math.min(width - 1, j + reach); z++) {
                        Arrays.fill(busy, z * width + Math.max(0, i - reach),
                                z * width + Math.min(width - 1, i + reach) + 1, true);
                    }
                }
            }
            return new Survey(busy, fromX, fromZ, block, width);
        }

        boolean busy(double x, double z) {
            int i = (int) Math.max(0, Math.min(width - 1, Math.round((x - minX) / block)));
            int j = (int) Math.max(0, Math.min(width - 1, Math.round((z - minZ) / block)));
            return busy[j * width + i];
        }
    }

    /** Collects rocks into the arrays of a {@link RockTile}. */
    private static final class Packer {

        private final SquareKey key;
        private short[] kind   = new short[64];
        private float[] place  = new float[64 * RockTile.PLACE];
        private int[]   look   = new int[64 * RockTile.LOOK];
        private float[] radius = new float[64];
        private int     count;
        private float   minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

        private final long seed;
        private final Supplier<Ground> fine;
        private Ground finest;      // made for the first plate
        private int[]  lies = {};
        private int    plates;

        /** @param fine makes the ground that plates are laid by */
        Packer(SquareKey key, long seed, Supplier<Ground> fine) {
            this.key  = key;
            this.seed = seed;
            this.fine = fine;
        }

        /** @param spot where it was laid, whose ground it rests on */
        void add(PlacedRock rock, Spot spot) {
            if (count == kind.length) {
                int length = 2 * count;
                kind   = Arrays.copyOf(kind, length);
                place  = Arrays.copyOf(place, length * RockTile.PLACE);
                look   = Arrays.copyOf(look, length * RockTile.LOOK);
                radius = Arrays.copyOf(radius, length);
            }
            double[] half = Laying.half(rock.kind());
            // the meshes are only about as large as their settings say, so room is left
            float reach = (float) (1.2 * rock.scale()
                    * Math.sqrt(half[0] * half[0] + half[1] * half[1] + half[2] * half[2]));
            if (rock.kind().form() == RockKind.Form.PLATE) reach += BENT;
            double dropped = Dropped.metres(rock, spot);
            reach += (float) dropped;
            double middleY = rock.y() + Laying.rotate(rock.turn(), 0, Laying.rise(rock.kind()) * rock.scale(), 0)[1];

            kind[count] = (short) rock.kind().id();
            int at = count * RockTile.PLACE;
            place[at]     = (float) (rock.x() - key.minX());
            place[at + 1] = (float) rock.y();
            place[at + 2] = (float) (rock.z() - key.minZ());
            place[at + 3] = (float) rock.scale();

            double[] q = rock.turn();
            int to = count * RockTile.LOOK;
            look[to]     = RockPacking.pair(q[0], q[1]);
            look[to + 1] = RockPacking.pair(q[2], q[3]);
            // the plane that touches the ground at the spot, followed to the mesh's origin; on sheer ground a level
            // one at the rock's foot, so that soil only gathers there and on its ledges
            boolean sheer = Laying.sheer(spot);
            look[to + 2] = sheer ? RockPacking.pair(0, 0) : RockPacking.pair(spot.nx, spot.nz);
            double ground = sheer ? Math.min(rock.y(), spot.height)
                    : spot.height - (spot.nx * (rock.x() - spot.x) + spot.nz * (rock.z() - spot.z)) / spot.ny;
            look[to + 3] = Float.floatToIntBits((float) ground);
            look[to + 4] = rock.soil();
            look[to + 5] = RockPacking.stone(spot.damp, spot.stone, dropped);

            if (rock.kind().form() == RockKind.Form.PLATE) {
                if (finest == null) finest = fine.get();
                if ((plates + 1) * PlateLie.WORDS > lies.length) {
                    lies = Arrays.copyOf(lies, Math.max(8, 2 * plates) * PlateLie.WORDS);
                }
                PlateLie.write(rock, finest, seed, lies, plates * PlateLie.WORDS);
                look[to + 2] = plates++;
            }

            radius[count] = reach;
            minY = Math.min(minY, (float) middleY - reach);
            maxY = Math.max(maxY, (float) middleY + reach);
            count++;
        }

        RockTile tile() {
            if (count == 0) minY = maxY = 0;
            return new RockTile(key, Arrays.copyOf(kind, count), Arrays.copyOf(place, count * RockTile.PLACE),
                    Arrays.copyOf(look, count * RockTile.LOOK), Arrays.copyOf(radius, count), minY, maxY,
                    Arrays.copyOf(lies, plates * PlateLie.WORDS));
        }
    }
}
