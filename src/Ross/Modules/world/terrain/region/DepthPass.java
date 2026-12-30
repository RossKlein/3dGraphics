package Ross.Modules.world.terrain.region;

import Ross.Modules.world.terrain.noise.NoiseLayer;

import java.util.Arrays;

import static Ross.Modules.world.terrain.noise.Curves.clamp;
import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/** Fills in water depth, coral, and where gravel runs from the beach into the water. */
public final class DepthPass implements RegionPass {

    /** Shelf widths are smoothed as whole numbers of this fraction of a metre, so the result stays exact. */
    private static final double SHELF_STEPS = 256;
    /** Cells to each side of the box the shelf widths are averaged over, twice: 48 m. */
    private static final int SMOOTH_RADIUS = 48 / RegionCoord.CELL_SIZE;
    /** As {@link #SMOOTH_RADIUS}, for seeing how unlike the coasts around a cell are: 128 m. */
    private static final int WIDE_RADIUS = 128 / RegionCoord.CELL_SIZE;
    /**
     * Metres the wide view counts in. Coarse, as squares of widths are added up as whole numbers, which must not
     * overflow.
     */
    private static final int WIDE_STEP = 4;
    /** Metres of spread in the shelf widths around a cell from which its drop is eased, and from where on fully. */
    private static final double UNLIKE_FROM = 70, UNLIKE_ALL = 150;
    /** Metres a drop is widened by for every metre of spread. */
    private static final double EASE = 3;
    /** Metres from the water within which land has a say in the smoothing: two wide boxes reach 362 m on the diagonal. */
    private static final float SMOOTH_BAND = 370f;

    /** Metres of water at the edge of the shallows, at least and at most, and by what share of it banks and hollows differ. */
    private static final double SHELF_LEAST = 15, SHELF_MOST = 32, UNEVEN = .35;
    /** Widths of the shallows from which on they are as deep as that, and the share of it where they are narrowest. */
    private static final double SHELF_WIDE = 180, SHELF_NARROW = .4;
    /** Metres that the bed falls off their edge, further out, and in some places on top of that. */
    private static final double DROP = 100, FAR = 190, DEEPER = 140;
    /** Metres over which it falls off the edge, at least and at most. */
    private static final double DROP_LEAST = 110, DROP_MOST = 450;
    /** What reefs have built the bed up by: a share of the depth, and at most so many metres. */
    private static final double BUILT = .42, BUILT_MOST = 10;
    /**
     * Cells to each side that depths are averaged over, twice, and the fraction of a metre that they are counted in for that.
     * The distance to a coast made of cells grows by flat facets, which would show as diamonds on the bed.
     */
    private static final int EVENED = 2, DEPTH_STEPS = 256;
    /** Metres of water at the line of the shore, which land counts as. */
    public static final float AT_SHORE = 1;
    /** How much of a reef there has to be, 0 to 1, for corals to grow. */
    private static final double GROWS = .3;
    /** Metres from the shore within which the sea floor is that of the beach. */
    private static final double BEFORE_BEACH = 150;
    /** How strong a coastal cliff has to be for gravel at its foot, and from where on in the noise of rock there is some. */
    private static final double CLIFF = .1, FALLEN = .42;

    @Override
    public void run(RegionWork work, LandRules rules) {
        int[] widths = shelfWidths(work, rules);
        int[] shelves = GridDistance.smooth(widths, RegionWork.SIZE, SMOOTH_RADIUS);
        int[] coarse = new int[widths.length], squares = new int[widths.length];
        for (int i = 0; i < widths.length; i++) {
            coarse[i] = (int) Math.round(widths[i] / (SHELF_STEPS * WIDE_STEP));
            squares[i] = coarse[i] * coarse[i];
        }
        int[] means = GridDistance.smooth(coarse, RegionWork.SIZE, WIDE_RADIUS);
        int[] meanSquares = GridDistance.smooth(squares, RegionWork.SIZE, WIDE_RADIUS);

        // as far beyond the region as the averages reach
        int first = RegionWork.PADDING - 2 * EVENED, end = RegionWork.SIZE - first;
        int[] depths = new int[widths.length];
        Arrays.fill(depths, Math.round(AT_SHORE * DEPTH_STEPS));
        for (int z = first; z < end; z++) {
            double wz = work.worldZ(z);
            for (int x = first; x < end; x++) {
                int i = work.index(x, z);
                if (work.land[i]) continue;

                double wx    = work.worldX(x);
                double shelf = shelves[i] / SHELF_STEPS;
                double d     = work.shore[i];

                // Between a cliffed coast and one with wide shallows the width jumps, and a drop that follows the jump
                // would be a straight wall across the sea bed. There the width leans to that of all the coasts around,
                // and the drop is spread out
                double mean   = means[i];
                double spread = WIDE_STEP * Math.sqrt(Math.max(0, meanSquares[i] - mean * mean));
                double unlike = smoothstep(UNLIKE_FROM, UNLIKE_ALL, spread);
                shelf += unlike * (WIDE_STEP * mean - shelf);

                double depth = depth(rules, wx, wz, d, shelf, EASE * unlike * spread);
                double reef  = reef(rules, wx, wz, d, shelf, work.humidity[i]);
                if (reef > GROWS && RegionWork.inRegion(x, z)) work.flags[i] |= Region.CORAL;
                depth -= reef * Math.min(BUILT_MOST, BUILT * depth);
                depths[i] = (int) Math.round(depth * DEPTH_STEPS);
            }
        }
        int[] even = GridDistance.smooth(depths, RegionWork.SIZE, EVENED);
        for (int z = RegionWork.PADDING; z < RegionWork.SIZE - RegionWork.PADDING; z++) {
            for (int x = RegionWork.PADDING; x < RegionWork.SIZE - RegionWork.PADDING; x++) {
                int i = work.index(x, z);
                if (!work.land[i]) work.depth[i] = even[i] / (float) DEPTH_STEPS;
                if (shingle(work, rules, i)) work.flags[i] |= Region.SHINGLE;
            }
        }
    }

    /** Whether a cell is of gravel, which in the water is as the nearest land is. */
    private static boolean shingle(RegionWork work, LandRules rules, int i) {
        if (work.shore[i] > BEFORE_BEACH) return false;
        int land = work.land[i] ? i : work.nearestLand[i];
        if (land == GridDistance.NONE) return false;
        if (work.biome[land] == Biome.ROCKY_BEACH.ordinal()) return true;
        return work.coastCliff[land] > CLIFF && rules.noise.at(NoiseLayer.ROCK,
                work.worldX(land % RegionWork.SIZE), work.worldZ(land / RegionWork.SIZE)) > FALLEN;
    }

    // ---- Shelf ------------------------------------------------------------

    /**
     * How far the shallows reach at every water cell, in {@link #SHELF_STEPS}, not yet smoothed. Each cell takes the
     * width from its nearest land, so the kind of coast decides it. Land near the water has its own width, so that it
     * joins the smoothing. Values on land further in mean nothing.
     */
    private static int[] shelfWidths(RegionWork work, LandRules rules) {
        int cells = RegionWork.SIZE * RegionWork.SIZE;
        int[] shelves = new int[cells];

        // Land first: the nearest land of any water cell is on the shore, so water can copy from it
        for (int i = 0; i < cells; i++) {
            if (work.land[i] && work.shore[i] <= SMOOTH_BAND) shelves[i] = toSteps(shelfAt(work, rules, i));
        }
        for (int i = 0; i < cells; i++) {
            if (work.land[i]) continue;
            int land = work.nearestLand[i];
            shelves[i] = land == GridDistance.NONE ? toSteps(260) : shelves[land];
        }
        return shelves;
    }

    /** Shelf width in metres off one land cell. */
    private static double shelfAt(RegionWork work, LandRules rules, int land) {
        if (nearSeaCliff(work, land)) return 12;

        double x = work.worldX(land % RegionWork.SIZE);
        double z = work.worldZ(land / RegionWork.SIZE);
        double shelf = 260 + 200 * rules.noise.at(NoiseLayer.SHELF, x, z) + 260 * (0.5 - work.water[land]);
        if (work.biome[land] == Biome.ROCKY_BEACH.ordinal()) shelf *= 0.6;
        return clamp(shelf, 12, 520);
    }

    /**
     * Whether this cell or one of the eight around it is coast with a cliff at the water's edge, however weak. That is
     * wider than {@link Region#SEA_CLIFF}, so that the deep water does not break up into single cells.
     */
    private static boolean nearSeaCliff(RegionWork work, int cell) {
        int x = cell % RegionWork.SIZE, z = cell / RegionWork.SIZE;
        for (int nz = Math.max(0, z - 1); nz <= Math.min(RegionWork.SIZE - 1, z + 1); nz++) {
            for (int nx = Math.max(0, x - 1); nx <= Math.min(RegionWork.SIZE - 1, x + 1); nx++) {
                int i = work.index(nx, nz);
                // Coastal first: inland strength also holds the mountains, inside the region only
                if (work.coastal[i] && work.cliff[i] > 0 && touchesWater(work, nx, nz)) return true;
            }
        }
        return false;
    }

    /** Whether water lies straight next to a cell. */
    private static boolean touchesWater(RegionWork work, int x, int z) {
        return x > 0 && !work.land[work.index(x - 1, z)]
            || x < RegionWork.SIZE - 1 && !work.land[work.index(x + 1, z)]
            || z > 0 && !work.land[work.index(x, z - 1)]
            || z < RegionWork.SIZE - 1 && !work.land[work.index(x, z + 1)];
    }

    private static int toSteps(double metres) { return (int) Math.round(metres * SHELF_STEPS); }

    // ---- Depth and coral --------------------------------------------------

    /**
     * Depth in metres {@code d} metres out: a gentle shelf, a drop off its edge, then deeper water further out.
     *
     * @param eased metres the drop is spread over on top of its own width
     */
    private static double depth(LandRules rules, double x, double z, double d, double shelf, double eased) {
        double out     = Math.pow(clamp(d / shelf, 0, 1), .85);
        double deepest = SHELF_LEAST + (SHELF_MOST - SHELF_LEAST) * smoothstep(-.6, .6, rules.noise.at(NoiseLayer.SHELF_DEPTH, x, z));
        deepest *= clamp(shelf / SHELF_WIDE, SHELF_NARROW, 1) * (1 + UNEVEN * rules.noise.at(NoiseLayer.SEA_BED, x, z));
        double depth = 1 + deepest * out + FAR * smoothstep(700, 2600, d);
        // The remaining terms are zero on the shelf, so their noise is not read there.
        if (d <= shelf) return depth;

        double drop = (DROP_LEAST + (DROP_MOST - DROP_LEAST) * smoothstep(-0.5, 0.6, rules.noise.at(NoiseLayer.DROP, x, z)))
                * clamp(shelf / 150, 0.45, 1) + eased;
        depth += DROP * smoothstep(0, 1, (d - shelf) / drop);

        double beyond = smoothstep(0, 1, (d - shelf - drop) / 500);
        if (beyond > 0) {
            depth += DEEPER * smoothstep(0.15, 0.6, rules.noise.at(NoiseLayer.DEEP, x, z)) * beyond;
        }
        return depth;
    }

    /**
     * 0 to 1: how much of a reef there is. They line the edge of wide shelves and grow in patches in the lagoon behind,
     * more where it is dry.
     */
    private static double reef(LandRules rules, double x, double z, double d, double shelf, double humidity) {
        double t = d / shelf;
        double here = smoothstep(120, 170, shelf) * smoothstep(25, 45, d) * smoothstep(.2, .32, t) * (1 - smoothstep(1.04, 1.16, t));
        if (here == 0) return 0;
        here *= smoothstep(-.02, .2, rules.noise.at(NoiseLayer.CORAL, x, z) + 1.2 * (0.5 - humidity));
        if (here == 0) return 0;

        double patch = rules.noise.at(NoiseLayer.CORAL_PATCH, x, z), edge = smoothstep(.66, .84, t);
        return here * (smoothstep(.28, .6, patch) * (1 - edge) + smoothstep(-.6, -.25, patch) * edge);
    }
}