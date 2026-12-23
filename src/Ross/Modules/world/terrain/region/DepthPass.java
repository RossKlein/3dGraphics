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
    /** Metres from the water within which land has a say in the smoothing: two boxes reach 136 m on the diagonal. */
    private static final float SMOOTH_BAND = 140f;
    /** Metres of water left over coral. */
    private static final double CORAL_DEPTH = 2;

    @Override
    public void run(RegionWork work, LandRules rules) {
        int[] shelves = smoothedShelves(work, rules);

        int first = RegionWork.PADDING, end = RegionWork.SIZE - RegionWork.PADDING;
        for (int z = first; z < end; z++) {
            double wz = work.worldZ(z);
            for (int x = first; x < end; x++) {
                int i = work.index(x, z);
                if (work.land[i]) continue;

                double wx    = work.worldX(x);
                double shelf = shelves[i] / SHELF_STEPS;
                double d     = work.shore[i];

                double depth = depth(rules, wx, wz, d, shelf);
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
     * How far the shallows reach at every water cell, in {@link #SHELF_STEPS}. Each cell takes the width from its
     * nearest land, so the kind of coast decides it, and smoothing hides the jumps between neighbouring stretches.
     * Land near the water joins the smoothing with its own width. Values on land mean nothing.
     */
    private static int[] smoothedShelves(RegionWork work, LandRules rules) {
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
        return GridDistance.smooth(shelves, RegionWork.SIZE, SMOOTH_RADIUS);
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

    /** Depth in metres {@code d} metres out: a gentle shelf, a drop off its edge, then deeper water further out. */
    private static double depth(LandRules rules, double x, double z, double d, double shelf) {
        double depth = 1 + 6 * Math.pow(clamp(d / shelf, 0, 1), 1.3) + 85 * smoothstep(700, 2600, d);
        // The remaining terms are zero on the shelf, so their noise is not read there.
        if (d <= shelf) return depth;

        double drop = (60 + 260 * smoothstep(-0.5, 0.6, rules.noise.at(NoiseLayer.DROP, x, z)))
                * clamp(shelf / 150, 0.35, 1);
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
