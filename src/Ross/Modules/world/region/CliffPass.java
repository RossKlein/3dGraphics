package Ross.Modules.world.region;

/** Fills in where coastal cliffs start, how far they spread and whether they meet the water. */
final class CliffPass {

    private CliffPass() { }

    static void run(RegionWork work, LandRules rules) {
        // 250 path units are 400 m, further than any cliff reaches
        int[] path = GridDistance.pathLength(findStarts(work, rules), work.land, RegionWork.SIZE, 250);

        for (int z = 0; z < RegionWork.SIZE; z++) {
            for (int x = 0; x < RegionWork.SIZE; x++) {
                int i = work.index(x, z);
                if (path[i] != Integer.MAX_VALUE) shape(work, rules, i, work.worldX(x), work.worldZ(z), path[i] * 1.6);
            }
        }
    }

    /** Dry, open coast is where cliffs grow from. */
    private static boolean[] findStarts(RegionWork work, LandRules rules) {
        boolean[] start = new boolean[RegionWork.SIZE * RegionWork.SIZE];
        for (int z = 0; z < RegionWork.SIZE; z++) {
            for (int x = 0; x < RegionWork.SIZE; x++) {
                int i = work.index(x, z);
                if (!work.canBeGreen[i] || work.humidity[i] >= 0.5) continue;
                double wx = work.worldX(x), wz = work.worldZ(z);
                start[i] = rules.noise.at(NoiseLayer.CLIFF_START, wx, wz)
                         + 0.1 * rules.noise.at(NoiseLayer.CLIFF_START_EDGE, wx, wz) > 0.2;
            }
        }
        return start;
    }

    /** Strength and flags of one cell that is {@code spread} metres over land from a start. */
    private static void shape(RegionWork work, LandRules rules, int i, double x, double z, double spread) {
        boolean coastal = work.coastal[i];
        double fine = rules.noise.at(NoiseLayer.FINE, x, z);
        double rocky = LandRules.smoothstep(-0.15, 0.45, rules.noise.at(NoiseLayer.ROCK, x, z));

        double strength = 0;
        if (rocky > 0) {
            double base = 110;
            if (!coastal) {
                double wetness = rules.wetness(x, z, work.humidity[i], work.shore[i]);
                base = 300 * (1 - 0.55 * LandRules.smoothstep(0.5, 0.7, wetness));
            }
            double reach = base * rocky * (1 + 0.3 * fine);
            if (reach > 0) strength = LandRules.clamp(1 - spread / reach, 0, 1);
        }

        int flag = 0;
        if (!coastal) {
            if (strength > 0) flag = Region.INLAND_CLIFF;
        } else if (rules.noise.at(NoiseLayer.CLIFF_TYPE, x, z) > 0) {
            if (spread < 200 + 60 * fine) {
                strength = Math.max(strength, 0.8);
                flag = Region.SEA_CLIFF;
            }
        } else {
            if (!work.green[i] || work.shore[i] <= 45 + 12 * fine) strength = 0;
            if (strength > 0) flag = Region.BEACH_CLIFF;
        }

        work.cliff[i] = (float) strength;
        work.flags[i] |= (byte) flag;
    }
}
