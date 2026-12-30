package Ross.Modules.world.terrain;

import Ross.Modules.nest.Nest;
import Ross.Modules.nest.NestSite;
import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.tree.Stand;
import Ross.Modules.tree.TreeSquare;
import Ross.Modules.tree.V;
import Ross.Modules.world.terrain.placement.Scatter;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * A nest on a tall tree in the jungle a little way behind a coast, for something to come down on from over the sea.
 *
 * @param seaward unit vector along the ground to where the sea lies
 */
public record LandingPlace(Nest nest, V seaward) {

    /** Metres from the coast that the tree stands at, about, and by how many more or fewer it may. */
    private static final float BEHIND = 280, GIVE = 100;

    /** Metres above the sea of the ground there, by the rough height that a region knows. */
    private static final float LOWEST = 4, HIGHEST = 90;

    /** Cells that it stays from the edge of a region at least, so that all that its trees go by lies in that one. */
    private static final int EDGE = 72;

    /** Cells between the places that are looked at. */
    private static final int EVERY = 4;

    /** Cells to either side by which it is told where the sea lies, and within which there is to be jungle. */
    private static final int AROUND = 10;

    /** Cells out over the sea, and cells inland, of which as many as possible are to be water and land. */
    private static final int OUT = 130, IN = 90;

    /** Of 3, enough not to look any further. */
    private static final double GOOD = 2.7;

    /** Metres around the place within which the tallest trees are looked at. */
    private static final double NEAR = 110;

    /** How many of those are, the tallest first, until a nest on one can be seen this well from where one comes, 0 to 1. */
    private static final int    TREES = 4;
    private static final double SEEN = .9;

    /**
     * Looks for one. Takes up to a few seconds, so it belongs on a worker.
     *
     * @param searched regions, in this order, until one of them has a good enough place
     * @param ahead    unit vector along which one comes down, given the one to the sea
     * @return the same one every time, or null if there is none or it was cancelled
     */
    public static LandingPlace find(TerrainPipeline pipeline, List<RegionCoord> searched, UnaryOperator<V> ahead, BooleanSupplier cancelled) {
        RegionCoord best  = null;
        int         bestX = 0, bestZ = 0;
        V           sea   = null;
        double      most  = 0;
        for (RegionCoord where : searched) {
            Region region = pipeline.regions.generate(where, cancelled);
            if (region == null) return null;
            for (int z = EDGE; z < RegionCoord.CELLS - EDGE; z += EVERY) {
                for (int x = EDGE; x < RegionCoord.CELLS - EDGE; x += EVERY) {
                    if (Math.abs(region.shoreDistance(x, z) - BEHIND) > GIVE || !region.biome(x, z).isJungle()) continue;
                    if (region.height(x, z) < LOWEST || region.height(x, z) > HIGHEST) continue;
                    V seaward = seaward(region, x, z);
                    if (seaward == null) continue;
                    double score = score(region, x, z, seaward);
                    if (score <= most) continue;
                    most  = score;
                    best  = where;
                    bestX = x;
                    bestZ = z;
                    sea   = seaward;
                }
            }
            if (most >= GOOD) break;
        }
        if (best == null) return null;
        Nest nest = nest(pipeline, best, (best.firstCellX() + bestX) * (double) RegionCoord.CELL_SIZE,
                         (best.firstCellZ() + bestZ) * (double) RegionCoord.CELL_SIZE, ahead.apply(sea), cancelled);
        return nest == null ? null : new LandingPlace(nest, sea);
    }

    /** Null where it is as far to it on all sides. */
    private static V seaward(Region region, int x, int z) {
        double alongX = region.shoreDistance(x - AROUND, z) - region.shoreDistance(x + AROUND, z);
        double alongZ = region.shoreDistance(x, z - AROUND) - region.shoreDistance(x, z + AROUND);
        double length = Math.hypot(alongX, alongZ);
        return length < 1 ? null : new V(alongX / length, 0, alongZ / length);
    }

    /** Shares of water out at sea, of land behind and of jungle all round, together 0 to 3. */
    private static double score(Region region, int x, int z, V seaward) {
        int first = Math.round((BEHIND + GIVE) / RegionCoord.CELL_SIZE) + 6;    // past a winding coast
        double water = 0, land = 0, jungle = 0;
        int    outs  = 0, ins = 0, all = 0;
        for (int cells = first; cells <= OUT; cells += 4) {
            Boolean wet = wet(region, x, z, seaward, cells);
            if (wet == null) break;
            outs++;
            if (wet) water++;
        }
        for (int cells = 0; cells <= IN; cells += 4) {
            Boolean wet = wet(region, x, z, seaward, -cells);
            if (wet == null) break;
            ins++;
            if (!wet) land++;
        }
        for (int dz = -AROUND; dz <= AROUND; dz += 2) {
            for (int dx = -AROUND; dx <= AROUND; dx += 2) {
                all++;
                if (region.biome(x + dx, z + dz).isJungle()) jungle++;
            }
        }
        return (outs == 0 ? 0 : water / outs) + (ins == 0 ? 0 : land / ins) + jungle / all;
    }

    /** Whether there is water so many cells towards the sea, or null beyond the region. */
    private static Boolean wet(Region region, int x, int z, V seaward, int cells) {
        int atX = (int) Math.round(x + seaward.x() * cells), atZ = (int) Math.round(z + seaward.z() * cells);
        if (atX < 0 || atZ < 0 || atX >= RegionCoord.CELLS || atZ >= RegionCoord.CELLS) return null;
        return region.shoreDistance(atX, atZ) < 0;
    }

    private record Candidate(TreeSquare stand, int tree, double tall) { }

    /** On one of the tallest trees near a place, or null if none stands there or it was cancelled. */
    private static Nest nest(TerrainPipeline pipeline, RegionCoord where, double x, double z, V ahead, BooleanSupplier cancelled) {
        // With its streams this time, as no tree stands in those.
        Region region = pipeline.region(where, cancelled);
        if (region == null) return null;
        // The rocks that trees keep off may ask for the one beside it.
        Map<RegionCoord, Region> regions = new HashMap<>(Map.of(where, region));
        TreeSquare.Trees layer = TreeSquare.Trees.TREES;
        Scatter trees = pipeline.scatters.stream().filter(each -> each.layers().contains(layer)).findFirst().orElseThrow();
        List<Candidate> all = new ArrayList<>();
        for (int sz = square(z - NEAR); sz <= square(z + NEAR); sz++) {
            for (int sx = square(x - NEAR); sx <= square(x + NEAR); sx++) {
                TreeSquare stand = (TreeSquare) trees.place(new SquareKey(layer, sx, sz), coord -> regions.computeIfAbsent(coord, other -> pipeline.region(other, cancelled)), cancelled);
                if (stand == null) return null;
                for (int i = 0; i < stand.count(); i++) {
                    V foot = stand.foot(i);
                    if (Math.hypot(foot.x() - x, foot.z() - z) > NEAR) continue;
                    all.add(new Candidate(stand, i, stand.place()[i * Square.PLACE + 3] * Stand.SHAPES.get(stand.kind()[i]).height()));
                }
            }
        }
        all.sort(Comparator.comparingDouble(Candidate::tall).reversed());
        NestSite best  = null;
        int      tried = 0;
        for (Candidate each : all) {
            if (cancelled.getAsBoolean()) return null;
            NestSite site = NestSite.on(each.stand, each.tree, ahead);
            if (site == null) continue;    // a palm
            if (best == null || site.open() > best.open()) best = site;
            if (best.open() >= SEEN || ++tried == TREES) break;
        }
        return best == null ? null : best.nest();
    }
    private static int square(double metres) { return (int) Math.floor(metres / TreeSquare.Trees.TREES.tile()); }
}
