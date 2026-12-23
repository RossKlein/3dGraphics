package Ross.Modules.world.region;

/** Fills in water depth and coral. */
final class DepthPass {

    /** Shelf widths are smoothed as whole numbers of this fraction of a metre, so the result stays exact. */
    private static final double SHELF_STEPS = 256;

    private DepthPass() { }

    static void run(RegionWork work, LandRules rules) {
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

                work.depth[i] = (float) depth(rules, wx, wz, d, shelf);
                if (hasCoral(rules, wx, wz, d, shelf, work.humidity[i])) work.flags[i] |= Region.CORAL;
            }
        }
    }

    // ---- Shelf ------------------------------------------------------------

    /**
     * How far the shallows reach at every water cell, in {@link #SHELF_STEPS}. Each cell takes the width from its
     * nearest land, so the kind of coast decides it, and smoothing hides the jumps between neighbouring stretches.
     */
    private static int[] smoothedShelves(RegionWork work, LandRules rules) {
        int cells = RegionWork.SIZE * RegionWork.SIZE;
        int[] shelves = new int[cells];
        // Many water cells share a nearest land cell. Zero means not worked out yet: no shelf is that narrow.
        int[] atLand = new int[cells];
        boolean[] sea = new boolean[cells];

        for (int i = 0; i < cells; i++) {
            if (work.land[i]) continue;
            sea[i] = true;

            int land = work.nearestLand[i];
            if (land == GridDistance.NONE) {
                shelves[i] = toSteps(260);
                continue;
            }
            if (atLand[land] == 0) atLand[land] = toSteps(shelfAt(work, rules, land));
            shelves[i] = atLand[land];
        }
        return GridDistance.smooth(shelves, sea, RegionWork.SIZE, 7);
    }

    /** Shelf width in metres off one land cell. */
    private static double shelfAt(RegionWork work, LandRules rules, int land) {
        if ((work.flags[land] & Region.SEA_CLIFF) != 0) return 12;

        double x = work.worldX(land % RegionWork.SIZE);
        double z = work.worldZ(land / RegionWork.SIZE);
        double shelf = 260 + 200 * rules.noise.at(NoiseLayer.SHELF, x, z) + 260 * (0.5 - work.water[land]);
        if (work.biome[land] == Biome.ROCKY_BEACH.ordinal()) shelf *= 0.6;
        return LandRules.clamp(shelf, 12, 520);
    }

    private static int toSteps(double metres) { return (int) Math.round(metres * SHELF_STEPS); }

    // ---- Depth and coral --------------------------------------------------

    /** Depth in metres {@code d} metres out: a gentle shelf, a drop off its edge, then deeper water further out. */
    private static double depth(LandRules rules, double x, double z, double d, double shelf) {
        double depth = 1 + 6 * Math.pow(LandRules.clamp(d / shelf, 0, 1), 1.3) + 85 * LandRules.smoothstep(700, 2600, d);
        // The remaining terms are zero on the shelf, so their noise is not read there.
        if (d <= shelf) return depth;

        double drop = (60 + 260 * LandRules.smoothstep(-0.5, 0.6, rules.noise.at(NoiseLayer.DROP, x, z)))
                * LandRules.clamp(shelf / 150, 0.35, 1);
        depth += 38 * LandRules.smoothstep(0, 1, (d - shelf) / drop);

        double beyond = LandRules.smoothstep(0, 1, (d - shelf - drop) / 500);
        if (beyond > 0) {
            depth += 70 * LandRules.smoothstep(0.15, 0.6, rules.noise.at(NoiseLayer.DEEP, x, z)) * beyond;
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
