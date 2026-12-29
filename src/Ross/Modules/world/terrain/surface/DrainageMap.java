package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.LandRules;
import Ross.Modules.world.terrain.region.RegionCoord;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Where water runs in and around one region, on cells of 64 m, from noise and the distance to the shore alone. Maps of
 * neighbours overlap and agree wherever both know the way to the sea, so rivers go on across borders without any region
 * waiting for another. After {@code prototype/terrain/drainage.c}.
 */
final class DrainageMap {

    static final int CELL = 64, REGION = RegionCoord.CELLS * RegionCoord.CELL_SIZE / CELL;
    /** Cells around the region in which rivers are followed, and beyond those in which only land and water are looked at. */
    static final int MARGIN = 64, BEYOND = 42;
    static final int SIDE = REGION + 2 * MARGIN;

    /** Squares of the world, metres, with one chance of a source each; and metres within which only the best is one. */
    private static final double SQUARE = 400, APART = 900;
    /** Metres above the sea that a source outside of cloud forest has at least. */
    private static final double SOURCE_HEIGHT = 115;
    /** Metres of a hollow from which on a river fills it, and cells of the largest lake: it is no higher than those take. */
    private static final double HOLLOW = 13;
    private static final int    LARGEST_LAKE = 70;

    /** Metres of a tableland, which is taken to be there on small islands too, from which on it is taken for a mountain. */
    private static final double TABLELAND = 40;

    private static final Detail ROLL = new Detail(32), FINE = new Detail(8);

    /** World index of the first cell each way. */
    final int firstX, firstZ;
    /** Metres above the sea of the dry ground without its mountains, below 0 for the sea; and with them. */
    final float[] ground = new float[SIDE * SIDE];
    private final float[] route = new float[SIDE * SIDE];
    /** Metres to the water, 0 for water. */
    private final float[] shore;
    /** To where the water of a cell runs, or -1; and whether the way is known down to the sea. */
    final int[]     next   = new int[SIDE * SIDE];
    final boolean[] proven = new boolean[SIDE * SIDE];
    /** Of cells that are part of a lake its level, else NaN; and of all in its hollow, which it is not to run deeper in. */
    final float[] lake = new float[SIDE * SIDE], hollow = new float[SIDE * SIDE];
    /** Of cells with much of a mountain, where a river is not shown yet. */
    final boolean[] mountain = new boolean[SIDE * SIDE];
    /** Cells in the region where a river springs. */
    final List<Integer> sources = new ArrayList<>();

    private final LandRules rules;
    private final HillLayer hills;
    private final long      seed;

    DrainageMap(long seed, LandRules rules, HillLayer hills, RegionCoord region) {
        this.seed  = seed;
        this.rules = rules;
        this.hills = hills;
        firstX = region.firstCellX() / (CELL / RegionCoord.CELL_SIZE) - MARGIN;
        firstZ = region.firstCellZ() / (CELL / RegionCoord.CELL_SIZE) - MARGIN;
        shore = shore();
        heights(shore);
        flood();
        lakes();
        sources(shore);
    }

    double x(int i) { return (firstX + i % SIDE) * (double) CELL; }
    double z(int i) { return (firstZ + i / SIDE) * (double) CELL; }

    /** Metres above the sea of the dry ground at any place in the map without its mountains, rather too low than too high near the coast. */
    double groundAt(double x, double z) {
        double gx = Math.max(0, Math.min(SIDE - 1.001, x / CELL - firstX)), gz = Math.max(0, Math.min(SIDE - 1.001, z / CELL - firstZ));
        int    i  = (int) gz * SIDE + (int) gx;
        double fx = gx - (int) gx, fz = gz - (int) gz;
        double off = (1 - fz) * ((1 - fx) * shore[i] + fx * shore[i + 1]) + fz * ((1 - fx) * shore[i + SIDE] + fx * shore[i + SIDE + 1]);
        return hills.height(x, z, Math.max(0, off - CELL / 2.), FINE);
    }

    // ---- Ground -----------------------------------------------------------

    /** Metres to the water, 0 for water. */
    private float[] shore() {
        int wide = SIDE + 2 * BEYOND;
        double most = 1e6;
        double[] up = new double[wide * wide];
        for (int x = 0; x < wide; x++) {
            double run = most;
            for (int z = 0; z < wide; z++) {
                run = rules.isLand((firstX - BEYOND + x) * (double) CELL, (firstZ - BEYOND + z) * (double) CELL) ? run + 1 : 0;
                up[z * wide + x] = run;
            }
            run = most;
            for (int z = wide - 1; z >= 0; z--) {
                run = up[z * wide + x] > 0 ? run + 1 : 0;
                up[z * wide + x] = Math.min(up[z * wide + x], run);
            }
        }
        float[] out = new float[SIDE * SIDE];
        for (int z = 0; z < SIDE; z++) {
            int row = (z + BEYOND) * wide + BEYOND;
            for (int x = 0; x < SIDE; x++) {
                if (up[row + x] == 0) continue;
                double least = BEYOND * BEYOND;
                for (int d = -BEYOND; d <= BEYOND; d++) {
                    double away = up[row + x + d];
                    least = Math.min(least, d * d + away * away);
                }
                out[z * SIDE + x] = (float) (CELL * Math.sqrt(least));
            }
        }
        return out;
    }

    private void heights(float[] shore) {
        for (int i = 0; i < ground.length; i++) {
            if (shore[i] == 0) {
                ground[i] = route[i] = -1;
                continue;
            }
            double much = rules.mountain(x(i), z(i), shore[i]), table = rules.tableland(x(i), z(i), shore[i]);
            ground[i]   = (float) Math.max(.5, hills.height(x(i), z(i), shore[i], ROLL));
            route[i]    = ground[i] + (float) (460 * much + table);
            mountain[i] = much > .12 || table > TABLELAND;
        }
    }

    // ---- Where water runs -------------------------------------------------

    /** Goes up from the sea by the lowest way. The map's edge is a way out as well, but one that is not known. */
    private void flood() {
        record Cell(float height, int at) implements Comparable<Cell> {
            @Override public int compareTo(Cell o) {
                // by position where equal, which is the same in every map
                int c = Float.compare(height, o.height);
                return c != 0 ? c : Integer.compare(at, o.at);
            }
        }
        float[] filled = hollow;
        Arrays.fill(filled, Float.NaN);
        Arrays.fill(next, -1);
        PriorityQueue<Cell> open = new PriorityQueue<>(4 * SIDE);
        for (int i = 0; i < route.length; i++) {
            int x = i % SIDE, z = i / SIDE;
            boolean sea = route[i] < 0;
            if (!sea && x > 0 && z > 0 && x < SIDE - 1 && z < SIDE - 1) continue;
            proven[i] = sea;
            filled[i] = route[i];
            open.add(new Cell(route[i], i));
        }
        while (!open.isEmpty()) {
            Cell cell = open.poll();
            for (int n = 0; n < 8; n++) {
                int to = beside(cell.at, n);
                if (to < 0 || !Float.isNaN(filled[to])) continue;
                next[to]   = cell.at;
                proven[to] = proven[cell.at];
                filled[to] = Math.max(route[to], cell.height);
                open.add(new Cell(filled[to], to));
            }
        }
    }

    private static final int[] ASIDE_X = {1, -1, 0, 0, 1, 1, -1, -1}, ASIDE_Z = {0, 0, 1, -1, 1, -1, 1, -1};

    private static int beside(int at, int n) {
        int x = at % SIDE + ASIDE_X[n], z = at / SIDE + ASIDE_Z[n];
        return x < 0 || z < 0 || x >= SIDE || z >= SIDE ? -1 : z * SIDE + x;
    }

    /** Turns how high hollows are filled into the lakes in the deep ones. */
    private void lakes() {
        float[] filled = hollow.clone();
        Arrays.fill(lake, Float.NaN);
        Arrays.fill(hollow, Float.NaN);
        boolean[] seen = new boolean[filled.length];
        int[]     open = new int[filled.length];
        for (int i = 0; i < filled.length; i++) {
            if (seen[i] || filled[i] <= route[i]) continue;
            int count = 0, done = 0;
            float deepest = 0;
            open[count++] = i;
            seen[i] = true;
            while (done < count) {
                int at = open[done++];
                deepest = Math.max(deepest, filled[at] - route[at]);
                for (int n = 0; n < 8; n++) {
                    int to = beside(at, n);
                    if (to < 0 || seen[to] || filled[to] <= route[to] || filled[to] != filled[at]) continue;
                    seen[to] = true;
                    open[count++] = to;
                }
            }
            // how high mountains are is only roughly known here
            boolean high = false;
            for (int n = 0; n < count; n++) high |= mountain[open[n]];
            if (deepest < HOLLOW || high) continue;
            float[] heights = new float[count];
            for (int k = 0; k < count; k++) heights[k] = route[open[k]];
            Arrays.sort(heights);
            float level = Math.min(filled[i] - 1, heights[Math.min(count, LARGEST_LAKE) - 1]);
            for (int k = 0; k < count; k++) {
                hollow[open[k]] = level;
                if (route[open[k]] < level) lake[open[k]] = level;
            }
        }
    }

    // ---- Sources ----------------------------------------------------------

    private record Source(double x, double z, double rank, int cell) { }

    private void sources(float[] shore) {
        double fromX = (firstX + MARGIN) * (double) CELL, fromZ = (firstZ + MARGIN) * (double) CELL, side = REGION * (double) CELL;
        List<Source> all = new ArrayList<>();
        for (long j = (long) Math.floor((fromZ - APART) / SQUARE); j <= Math.floor((fromZ + side + APART) / SQUARE); j++) {
            for (long i = (long) Math.floor((fromX - APART) / SQUARE); i <= Math.floor((fromX + side + APART) / SQUARE); i++) {
                double x = (i + .15 + .7 * chance(seed, i, j, 1)) * SQUARE, z = (j + .15 + .7 * chance(seed, i, j, 2)) * SQUARE;
                int cell = (int) (Math.round(z / CELL) - firstZ) * SIDE + (int) (Math.round(x / CELL) - firstX);
                if (shore[cell] < 340) continue;    // the coast
                double much = rules.mountain(x, z, shore[cell]), height = rules.roughHeight(x, z, shore[cell], much, 0);
                Biome biome = rules.inlandBiome(x, z, shore[cell], rules.wetness(x, z, rules.humidity(x, z), shore[cell]), much);
                double share = switch (biome) {
                    case CLOUD_FOREST -> .6;
                    case CLEARING     -> height > SOURCE_HEIGHT ? .5 : 0;
                    case DENSE_JUNGLE -> height > SOURCE_HEIGHT ? .22 : 0;
                    default           -> 0;
                };
                if (chance(seed, i, j, 3) < share) all.add(new Source(x, z, height + 120 * chance(seed, i, j, 5), cell));
            }
        }
        for (Source one : all) {
            if (one.x < fromX || one.z < fromZ || one.x >= fromX + side || one.z >= fromZ + side || !proven[one.cell]) continue;
            boolean best = true;
            for (Source other : all) {
                best &= other == one || other.rank < one.rank || Math.hypot(other.x - one.x, other.z - one.z) > APART;
            }
            if (best) sources.add(one.cell);
        }
    }

    /** 0 to 1, by a place of a lattice and what it is for. */
    static double chance(long seed, long i, long j, int what) {
        long h = seed ^ (i * 0x9E3779B97F4A7C15L) ^ (j * 0xC2B2AE3D27D4EB4FL) ^ (what * 0xD6E8FEB86659FD93L);
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return ((h ^ (h >>> 31)) >>> 11) * 0x1p-53;
    }
}