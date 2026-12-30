package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.Region;
import Ross.Modules.world.terrain.region.RegionCoord;
import Ross.Modules.world.terrain.region.Waters;

import java.util.Arrays;
import java.util.PriorityQueue;
import java.util.SplittableRandom;

/**
 * Finds the streams and ponds of a region from the way rain runs off its dry ground. Water runs from each point of a
 * coarse grid to a lower one beside it, down to the sea or into a pond at the bottom of a hollow, and is a stream from
 * where enough has gathered. A stream cuts through what is slightly in its way.
 *
 * <p>Each region is worked out by itself: no water crosses a border, which there is one of in 8 km.
 * Holds no state, so any number of threads may use one at once.
 */
public final class WaterCourses {

    /** Metres between points of the grid; the cells at the border that are left out; and points along a side. */
    private static final double STEP = 32;
    private static final int    LEFT_OUT = 3, N = (int) (RegionCoord.CELLS * RegionCoord.CELL_SIZE / STEP) - 2 * LEFT_OUT;

    /** Metres of a hollow from which on water stays in it and does not cut its way out. */
    private static final double HOLLOW = 5;
    /** Points whose rain it takes to make a stream, of a wet climate, and to make a pond in a hollow. */
    private static final double STREAM = 160, HOLLOW_POND = 60;
    /** Metres that a stream is long at least if it ends in the sea, and in a river or lake; and one that joins another. */
    private static final double LONG = 800, LONG_BY_RIVER = 450, LONG_BRANCH = 300;
    /** Half its width where it springs. */
    private static final double SPRING = .4;
    /** Half the width of the pool it springs from, at least and more by chance; and metres that the ground around that may differ in height. */
    private static final double POOL_LEAST = 4.6, POOL_MORE = 2.4, POOL_UNEVEN = 7;
    /** How deep its shaft is, by half its width. */
    private static final double POOL_DEEP = 1.6;
    /** Metres that noise adds to the ground water runs by, or it would run straight down even slopes. */
    private static final double STRAY = 1.5;
    /** Half the width of a stream, metres: at least, and more by the root of the points whose rain it has; and at most. */
    private static final double NARROWEST = 1.3, WIDER = .1, WIDEST = 19;
    /** By how much more that is far from where a stream ends, and there; and metres before its end from which on it widens to that. */
    private static final double INLAND = 1.3, AT_THE_END = 4, WIDENS = 1800;
    /** Metres from its spring over which it grows to its width, and half of what it joins that it is at most. */
    private static final double GROWN = 350, OF_RIVER = .6;
    /** Metres that the water lies below the lowest ground beside it. */
    private static final double SUNK = .45;
    /** The share of the points of slow streams where they widen to a pond, and the drop to the next point up to which one is slow. */
    private static final double WIDENED = .09, SLOW = .8;
    /** Straight pieces from one point of the grid to the next. */
    private static final int    PIECES = 4;
    /** Metres of the squares of which some have a pond without a stream. */
    private static final double POND_SQUARE = 400;
    /** Metres from a river's edge at which a stream is taken to have reached it. */
    private static final double REACHED = 14;

    private static final Detail FINE = new Detail(1);

    private final long      seed;
    private final Surface   dry;
    private final RockNoise noise;

    /** @param dry the ground without streams and ponds */
    public WaterCourses(long seed, Surface dry, RockNoise noise) {
        this.seed  = seed;
        this.dry   = dry;
        this.noise = noise;
    }

    public Waters find(Region region) { return new Search(region).run(); }

    /** The work on one region. */
    private final class Search {

        private final double originX, originZ;
        private final SurfaceProbe probe;
        private final SplittableRandom random;
        private final Waters.Builder out;

        // By point of the grid
        private final float[]  height = new float[N * N];
        private final int[]    look   = new int[N * N];
        private final double[] runs   = new double[N * N];     // the ground as water runs by it
        private final double[] filled = new double[N * N];     // as high as water must rise to get away
        private final int[]    next   = new int[N * N];        // to where water runs, or -1 where it stays
        private final int[]    order  = new int[N * N];        // from the lowest up, each after where its water runs
        private int            ordered;
        private final double[] rain   = new double[N * N];
        private final boolean[] stream = new boolean[N * N];
        private final double[] px = new double[N * N], pz = new double[N * N];
        private final double[] endLevel = new double[N * N];
        private final double[] floor    = new double[N * N];   // the level of what its water ends in
        private final boolean[] river   = new boolean[N * N];
        private final double[] up       = new double[N * N];   // the longest way that a stream has behind it
        private final double[] half     = new double[N * N];
        private final Waters    rivers;

        Search(Region region) {
            rivers  = region.rivers();
            originX = region.firstCellX * (double) RegionCoord.CELL_SIZE;
            originZ = region.firstCellZ * (double) RegionCoord.CELL_SIZE;
            random  = new SplittableRandom(seed * 31 + region.firstCellX * 0x9E3779B97F4A7C15L + region.firstCellZ * 0xC2B2AE3D27D4EB4FL);
            out     = Waters.streams(originX, originZ);
            double far = RegionCoord.CELLS * (double) RegionCoord.CELL_SIZE - 64;
            // nothing asks for more than this region
            probe = dry.probe(where -> region, originX + 48, originZ + 48, originX + far, originZ + far);
            dry.fill(x(0), z(0), STEP, N, where -> region, height, look);
        }

        private double x(int i) { return originX + (i % N + LEFT_OUT + .5) * STEP; }
        private double z(int i) { return originZ + (i / N + LEFT_OUT + .5) * STEP; }
        private GroundType type(int i) { return GroundType.at(look[i] & 0xFF); }
        /** Or a river: where streams end. */
        private boolean sea(int i) { return height[i] <= 0 || river[i]; }
        private boolean rocky(int i) { return (look[i] >>> 24) > 80; }

        Waters run() {
            for (int i = 0; i < N * N; i++) runs[i] = height[i] + STRAY * noise.smooth(RockNoise.WATER_RUNS, 110, x(i), z(i), FINE);
            Waters.At at = new Waters.At();
            for (int i = 0; i < N * N; i++) {
                rivers.at(x(i), z(i), at);
                if (at.edge >= REACHED) rivers.arm(x(i), z(i), 0, at);
                river[i] = at.edge < REACHED;
                if (river[i]) floor[i] = at.level;
            }
            boolean[] ends = new boolean[N * N];
            boolean   any  = false;
            for (int i = 0; i < N * N; i++) any |= ends[i] = sea(i);
            if (!any) ends[lowest()] = true;
            flood(ends);
            hollows(ends);
            flood(ends);
            gather();
            prune();
            widths();
            streams();
            ponds(out.build());
            return out.build();
        }

        // ---- Where water runs ---------------------------------------------

        private int lowest() {
            int least = 0;
            for (int i = 1; i < N * N; i++) if (runs[i] < runs[least]) least = i;
            return least;
        }

        /** From where water ends, goes up to every point by the lowest way there is. */
        private void flood(boolean[] ends) {
            Arrays.fill(filled, Double.MAX_VALUE);
            ordered = 0;
            PriorityQueue<Long> open = new PriorityQueue<>();
            for (int i = 0; i < N * N; i++) {
                if (!ends[i]) continue;
                filled[i] = runs[i];
                next[i]   = -1;
                open.add(key(i));
            }
            while (!open.isEmpty()) {
                int at = (int) (open.poll() & 0xFFFFFFFFL);
                order[ordered++] = at;
                for (int n = 0; n < 9; n++) {
                    int to = beside(at, n);
                    if (to < 0 || filled[to] != Double.MAX_VALUE) continue;
                    // a little up, so that it runs on across what is filled
                    filled[to] = Math.max(runs[to], filled[at] + .01);
                    next[to]   = at;
                    open.add(key(to));
                }
            }
            // down the steepest way and not the first that was found
            for (int i = 0; i < N * N; i++) {
                if (next[i] < 0) continue;
                double most = 0;
                for (int n = 0; n < 9; n++) {
                    int to = beside(i, n);
                    if (to < 0 || filled[to] >= filled[i]) continue;
                    double steep = (filled[i] - filled[to]) / (n % 2 == 1 ? 1 : 1.414);
                    if (steep > most && before(to, i)) {
                        most    = steep;
                        next[i] = to;
                    }
                }
            }
        }

        /** In whole millimetres, then by point, so that it is the same on every run. */
        private long key(int i) { return Math.round((filled[i] + 1000) * 1000) << 32 | i; }

        private boolean before(int to, int i) { return key(to) < key(i); }

        /** One of the points around, 4 being itself, which is left out as are those off the grid. */
        private int beside(int at, int n) {
            int cx = at % N + n % 3 - 1, cz = at / N + n / 3 - 1;
            return n == 4 || cx < 0 || cz < 0 || cx >= N || cz >= N ? -1 : cz * N + cx;
        }

        /** Water also ends at the bottom of each deep hollow. */
        private void hollows(boolean[] ends) {
            boolean[] seen = new boolean[N * N];
            int[]     open = new int[N * N];
            for (int i = 0; i < N * N; i++) {
                if (seen[i] || filled[i] - runs[i] <= HOLLOW) continue;
                int count = 0, done = 0, least = i;
                open[count++] = i;
                seen[i] = true;
                while (done < count) {
                    int at = open[done++];
                    if (runs[at] < runs[least]) least = at;
                    for (int n = 0; n < 9; n++) {
                        int to = beside(at, n);
                        if (to < 0 || seen[to] || filled[to] - runs[to] <= HOLLOW) continue;
                        seen[to] = true;
                        open[count++] = to;
                    }
                }
                ends[least] = true;
            }
        }

        private void gather() {
            for (int k = ordered - 1; k >= 0; k--) {
                int i = order[k];
                rain[i] += wet(type(i));
                if (next[i] < 0) continue;
                rain[next[i]] += rain[i];
                // it does not spring from bare rock
                stream[i] |= rain[i] >= STREAM && !rocky(i) && !sea(i);
                if (stream[i]) stream[next[i]] = true;
            }
        }

        /** Leaves out what springs in the open, where it would begin for no reason that can be seen, and what is short. */
        private void prune() {
            int[]    main = new int[N * N];
            Arrays.fill(main, -1);
            for (int k = ordered - 1; k >= 0; k--) {
                int i = order[k];
                if (sea(i) || !stream[i]) continue;
                if (main[i] < 0 && !wooded(i)) {
                    stream[i] = false;
                    continue;
                }
                int to = next[i];
                if (to < 0) continue;
                double way = up[i] + STEP * (Math.abs(to - i) == 1 || Math.abs(to - i) == N ? 1 : 1.414);
                if (main[to] >= 0 && way <= up[to]) continue;
                up[to]   = way;
                main[to] = i;
            }
            for (int k = 0; k < ordered; k++) {
                int i = order[k], to = next[i];
                if (sea(i) || !stream[i]) continue;
                // one that ends in a hollow looks as if it ended nowhere
                if (to < 0)       stream[i] = false;
                else if (sea(to)) stream[i] = up[i] >= (river[to] ? LONG_BY_RIVER : LONG);
                else              stream[i] = stream[to] && (main[to] == i || up[i] >= LONG_BRANCH);
            }
        }

        /** In forest, and not just at its edge. */
        private boolean wooded(int i) {
            for (int n = 0; n < 9; n++) {
                int at = n == 4 ? i : beside(i, n);
                if (at < 0) continue;
                switch (type(at)) {
                    case DENSE_JUNGLE, CLOUD_FOREST, SWAMP_FOREST, LIGHT_CANOPY -> { }
                    default -> { return false; }
                }
            }
            return true;
        }

        private static double wet(GroundType type) {
            return switch (type) {
                case WET_SAND              -> 0;
                case DRY_SCRUB             -> .2;
                case SAND, ROCKY_BEACH     -> .3;
                case COAST_GRASS, DUNES    -> .5;
                case GRASSLAND             -> .6;
                case SWAMP_FOREST, CLOUD_FOREST -> 1.25;
                default                    -> 1;
            };
        }

        // ---- Streams ------------------------------------------------------

        private double half(int i) { return half[i]; }

        /** Wider and wider down to the end, so that only those far inland are small. */
        private void widths() {
            double[] left = new double[N * N], most = new double[N * N];
            Waters.At at = new Waters.At();
            for (int k = 0; k < ordered; k++) {
                int i = order[k], to = next[i];
                most[i] = WIDEST;
                if (river[i]) {
                    rivers.at(x(i), z(i), at);
                    if (at.edge < REACHED) most[i] = Math.min(WIDEST, Math.max(3, OF_RIVER * at.half));
                }
                if (to >= 0 && !sea(i)) {
                    left[i] = left[to] + STEP * (Math.abs(to - i) == 1 || Math.abs(to - i) == N ? 1 : 1.414);
                    most[i] = most[to];
                }
                double near = Math.max(0, 1 - left[i] / WIDENS), more = INLAND + (AT_THE_END - INLAND) * Math.pow(near, 1.5);
                half[i] = Math.min(most[i], more * (NARROWEST + WIDER * Math.sqrt(rain[i]))) * Math.min(1, .25 + up[i] / GROWN);
            }
        }

        private void streams() {
            // the largest of those that run into each
            int[] main = new int[N * N];
            Arrays.fill(main, -1);
            for (int i = 0; i < N * N; i++) {
                px[i] = x(i) + random.nextDouble(-11, 11);
                pz[i] = z(i) + random.nextDouble(-11, 11);
                if (stream[i] && next[i] >= 0 && (main[next[i]] < 0 || rain[i] > rain[main[next[i]]])) main[next[i]] = i;
            }
            for (int pass = 0; pass < 2; pass++) {
                double[] x = px.clone(), z = pz.clone();
                for (int i = 0; i < N * N; i++) {
                    if (!stream[i] || next[i] < 0 || main[i] < 0) continue;
                    px[i] = .5 * x[i] + .25 * (x[next[i]] + x[main[i]]);
                    pz[i] = .5 * z[i] + .25 * (z[next[i]] + z[main[i]]);
                }
            }
            double[] middle = new double[2];
            for (int i = 0; i < N * N; i++) {
                if (!river[i] || height[i] <= 0) continue;
                middle[0] = px[i];
                middle[1] = pz[i];
                rivers.middle(x(i), z(i), 200, middle);
                px[i] = middle[0];
                pz[i] = middle[1];
            }
            // what each ends in, from there up
            for (int k = 0; k < ordered; k++) {
                int i = order[k];
                if (next[i] >= 0) {
                    floor[i] = floor[next[i]];
                } else if (!sea(i) && rain[i] >= HOLLOW_POND) {
                    double radius = Math.min(38, 10 + .45 * Math.sqrt(rain[i]));
                    floor[i] = Math.max(0, around(px[i], pz[i], radius)[0] - SUNK);
                    pond(px[i], pz[i], radius, floor[i]);
                }
            }
            // and the streams, from their springs down
            Arrays.fill(endLevel, Double.MAX_VALUE);
            for (int k = ordered - 1; k >= 0; k--) {
                int i = order[k];
                if (!stream[i] || sea(i)) continue;
                boolean spring = true;
                double  least  = Double.MAX_VALUE;
                double[][] runs = new double[9][];
                for (int n = 0; n < 9; n++) {
                    int from = beside(i, n);
                    if (from < 0 || next[from] != i || !stream[from]) continue;
                    spring  = false;
                    runs[n] = curve(i, middleX(from), middleZ(from), half(from), endLevel[from]);
                    least   = Math.min(least, runs[n][3 * PIECES + 2]);
                }
                if (spring) {
                    runs[4] = curve(i, px[i], pz[i], SPRING, pool(i));
                    least   = runs[4][3 * PIECES + 2];
                }
                endLevel[i] = least;
                boolean widened = next[i] >= 0 && !rocky(i) && height[i] - height[next[i]] < SLOW && random.nextDouble() < WIDENED;
                for (int n = 0; n < 9; n++) {
                    double[] run = runs[n];
                    if (run == null) continue;
                    run[3 * PIECES + 2] = least;
                    int    from  = beside(i, n);
                    double first = from < 0 || n == 4 ? SPRING : half(from), last = half(i);
                    for (int p = 0; p < PIECES; p++) {
                        double a = first + (last - first) * p / PIECES, b = first + (last - first) * (p + 1) / PIECES;
                        out.stream(run[3 * p], run[3 * p + 1], a, run[3 * p + 2], run[3 * p + 3], run[3 * p + 4], b, run[3 * p + 5], Math.min(2.4, .45 + .24 * b), 0);
                    }
                }
                if (widened) widen(i);
            }
        }

        /** The pool that a stream springs from. Returns its level, or the greatest number there is if there is no room for one. */
        private double pool(int i) {
            // not by the chance that all else here follows from, or every pond would move
            double radius = POOL_LEAST + POOL_MORE * DrainageMap.chance(seed, Math.round(x(i)), Math.round(z(i)), 22);
            if (rivers.distance(px[i], pz[i], 60) < radius + 8) return Double.MAX_VALUE;
            double[] rim = around(px[i], pz[i], radius);
            if (rim[1] - rim[0] > POOL_UNEVEN) return Double.MAX_VALUE;
            double level = Math.max(floor[i], Math.min(rim[0], ground(px[i], pz[i])) - SUNK);
            out.spring(px[i], pz[i], radius, level, POOL_DEEP * radius);
            return level;
        }

        /** Where a stream leaves what belongs to one point for the next. */
        private double middleX(int i) { return middle(px, i); }
        private double middleZ(int i) { return middle(pz, i); }

        private double middle(double[] p, int i) {
            if (next[i] < 0) return p[i];
            return sea(next[i]) ? p[next[i]] : .5 * (p[i] + p[next[i]]);
        }

        /** Bends from where water comes to a point to where it leaves: x, z and level of the ends of its pieces. */
        private double[] curve(int i, double fromX, double fromZ, double fromHalf, double level) {
            double[] run = new double[3 * PIECES + 3];
            double   toX = middleX(i), toZ = middleZ(i);
            for (int p = 0; p <= PIECES; p++) {
                double t = p / (double) PIECES, s = 1 - t;
                double x = s * s * fromX + 2 * s * t * px[i] + t * t * toX, z = s * s * fromZ + 2 * s * t * pz[i] + t * t * toZ;
                double ax = s * (px[i] - fromX) + t * (toX - px[i]), az = s * (pz[i] - fromZ) + t * (toZ - pz[i]), length = Math.max(1e-6, Math.hypot(ax, az));
                double out = fromHalf + t * (half(i) - fromHalf) + 3;
                double low = Math.min(ground(x, z), Math.min(ground(x - out * az / length, z + out * ax / length), ground(x + out * az / length, z - out * ax / length)));
                // never up again, nor below what it ends in
                if (p > 0 || level == Double.MAX_VALUE) level = Math.max(floor[i], Math.min(level, low - SUNK));
                run[3 * p]     = x;
                run[3 * p + 1] = z;
                run[3 * p + 2] = level;
            }
            return run;
        }

        private double ground(double x, double z) {
            probe.moveTo(x, z);
            return probe.height();
        }

        /** A pond in the course of a stream, where it leaves a point. */
        private void widen(int i) {
            double radius = random.nextDouble(8, 24) + half(i), x = middleX(i), z = middleZ(i);
            double level  = endLevel[i], shore = around(x, z, radius)[0] - .35;
            if (sea(next[i]) || shore < level - .15) return;     // would run over
            pond(x, z, radius, level);
        }

        // ---- Ponds --------------------------------------------------------

        /** The lowest and the highest ground on a circle and in its middle. */
        private double[] around(double x, double z, double radius) {
            double low = ground(x, z), high = low;
            for (int k = 0; k < 10; k++) {
                double a = k * Math.PI / 5, h = ground(x + (radius + 4) * Math.cos(a), z + (radius + 4) * Math.sin(a));
                // the middle of a hollow may lie as low as it likes
                low  = k == 0 ? h : Math.min(low, h);
                high = Math.max(high, h);
            }
            return new double[] {low, high};
        }

        /** Some round pieces that overlap. */
        private void pond(double x, double z, double radius, double level) {
            double deep = Math.min(2.6, .7 + .06 * radius), a = random.nextDouble(2 * Math.PI);
            out.pond(x, z, .72 * radius, level, deep);
            for (int k = 0; k < 3; k++) {
                a += random.nextDouble(1.5, 2.7);
                double part = random.nextDouble(.38, .60) * radius, off = radius - part;
                out.pond(x + off * Math.cos(a), z + off * Math.sin(a), part, level, .8 * deep);
            }
        }

        /** Ponds by themselves, on level ground away from streams. */
        private void ponds(Waters streams) {
            int count = (int) (RegionCoord.CELLS * RegionCoord.CELL_SIZE / POND_SQUARE) - 1;
            for (int j = 0; j < count; j++) {
                for (int i = 0; i < count; i++) {
                    double x = originX + (i + .5 + random.nextDouble(.15, .85)) * POND_SQUARE, z = originZ + (j + .5 + random.nextDouble(.15, .85)) * POND_SQUARE;
                    double chance = random.nextDouble(), large = random.nextDouble();
                    probe.moveTo(x, z);
                    if (probe.shore() < 90 || probe.bare() > .05) continue;
                    // chance of one, and its least and greatest radius
                    double[] by = switch (probe.ground()) {
                        case SWAMP_FOREST -> new double[] {.65, 24, 62};
                        case CLOUD_FOREST -> new double[] {.60, 18, 34};
                        case CLEARING     -> new double[] {.50, 18, 40};
                        case DENSE_JUNGLE -> new double[] {.22, 16, 34};
                        case LIGHT_CANOPY -> new double[] {.08, 14, 28};
                        case GRASSLAND    -> new double[] {.05, 14, 28};
                        default           -> null;
                    };
                    if (by == null || chance > by[0]) continue;
                    double radius = by[1] + (by[2] - by[1]) * large;
                    if (x - originX < radius + 60 || z - originZ < radius + 60) continue;
                    if (Math.min(streams.distance(x, z, 120), rivers.distance(x, z, 120)) < radius + 24) continue;
                    double[] rim = around(x, z, radius);
                    if (rim[1] - rim[0] > 2 + .11 * radius) continue;
                    pond(x, z, radius, rim[0] - .35);
                }
            }
        }
    }
}