package Ross.Modules.world.terrain.region;

import Ross.Modules.world.terrain.noise.NoiseLayer;

import static Ross.Modules.world.terrain.noise.Curves.clamp;
import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/** Fills in water depth and coral. */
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
    /** Metres of water left over coral. */
    private static final double CORAL_DEPTH = 2;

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

        int first = RegionWork.PADDING, end = RegionWork.SIZE - RegionWork.PADDING;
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
                if (hasCoral(rules, wx, wz, d, shelf, work.humidity[i])) {
                    work.flags[i] |= Region.CORAL;
                    depth = Math.min(depth, CORAL_DEPTH);
                }
                work.depth[i] = (float) depth;
            }
        }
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
        double depth = 1 + 6 * Math.pow(clamp(d / shelf, 0, 1), 1.3) + 85 * smoothstep(700, 2600, d);
        // The remaining terms are zero on the shelf, so their noise is not read there.
        if (d <= shelf) return depth;

        double drop = (60 + 260 * smoothstep(-0.5, 0.6, rules.noise.at(NoiseLayer.DROP, x, z)))
                * clamp(shelf / 150, 0.35, 1) + eased;
        depth += 38 * smoothstep(0, 1, (d - shelf) / drop);

        double beyond = smoothstep(0, 1, (d - shelf - drop) / 500);
        if (beyond > 0) {
            depth += 70 * smoothstep(0.15, 0.6, rules.noise.at(NoiseLayer.DEEP, x, z)) * beyond;
        }
        return depth;
    }

    /** Coral lines the edge of wide shelves and grows in patches in the lagoon behind, more where it is dry. */
    private static boolean hasCoral(LandRules rules, double x, double z, double d, double shelf, double humidity) {
        if (shelf <= 140 || d <= 32) return false;

        double t = d / shelf;
        if (t < 0.3 || t > 1.08) return false;
        if (rules.noise.at(NoiseLayer.CORAL, x, z) + 1.2 * (0.5 - humidity) <= 0.05) return false;

        double patch = rules.noise.at(NoiseLayer.CORAL_PATCH, x, z);
        return t >= 0.78 ? patch > -0.45 : patch > 0.5;
    }
}
