package Ross.Modules.world.terrain;

import Ross.Modules.scatter.Square;
import Ross.Modules.scatter.SquareKey;
import Ross.Modules.tree.Stand;
import Ross.Modules.tree.TreeSquare;
import Ross.Modules.tree.V;
import Ross.Modules.world.terrain.placement.Scatter;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * A tall tree in the jungle a little way behind a coast, for something to come down on from over the sea.
 *
 * @param top     of the tree, in the world
 * @param seaward unit vector along the ground to where the sea lies
 */
public record LandingPlace(V top, V seaward) {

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

    /** Metres around the place within which the tallest tree is taken. */
    private static final double NEAR = 110;

    /**
     * Looks for one. Takes up to a few seconds, so it belongs on a worker.
     *
     * @param searched regions, in this order, until one of them has a good enough place
     * @return the same one every time, or null if there is none or it was cancelled
     */
    public static LandingPlace find(TerrainPipeline pipeline, List<RegionCoord> searched, BooleanSupplier cancelled) {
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
        V top = tallest(pipeline, best, (best.firstCellX() + bestX) * (double) RegionCoord.CELL_SIZE,
                        (best.firstCellZ() + bestZ) * (double) RegionCoord.CELL_SIZE, cancelled);
        return top == null ? null : new LandingPlace(top, sea);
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

    /** The top of the tallest tree near a place, or null if none stands there or it was cancelled. */
    private static V tallest(TerrainPipeline pipeline, RegionCoord where, double x, double z, BooleanSupplier cancelled) {
        // With its streams this time, as no tree stands in those.
        Region region = pipeline.region(where, cancelled);
        if (region == null) return null;
        TreeSquare.Trees layer = TreeSquare.Trees.TREES;
        Scatter trees = pipeline.scatters.stream().filter(each -> each.layers().contains(layer)).findFirst().orElseThrow();
        V      top  = null;
        double most = 0;
        for (int sz = square(z - NEAR); sz <= square(z + NEAR); sz++) {
            for (int sx = square(x - NEAR); sx <= square(x + NEAR); sx++) {
                SquareKey  key   = new SquareKey(layer, sx, sz);
                TreeSquare stand = (TreeSquare) trees.place(key, coord -> coord.equals(where) ? region : null, cancelled);
                if (stand == null) return null;
                for (int i = 0; i < stand.count(); i++) {
                    float[] place = stand.place();
                    int     at    = i * Square.PLACE;
                    double  treeX = key.minX() + place[at], treeZ = key.minZ() + place[at + 2];
                    double  tall  = place[at + 3] * Stand.SHAPES.get(stand.kind()[i]).height();
                    if (tall <= most || Math.hypot(treeX - x, treeZ - z) > NEAR) continue;
                    most = tall;
                    top  = new V(treeX, place[at + 1] + tall, treeZ);
                }
            }
        }
        return top;
    }

    private static int square(double metres) { return (int) Math.floor(metres / TreeSquare.Trees.TREES.tile()); }
}
