package Ross.Modules.world.terrain.region;

import Ross.Modules.world.terrain.noise.NoiseLayer;

import static Ross.Modules.world.terrain.noise.Curves.clamp;
import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/** Fills in where coastal cliffs start, how far they spread and whether they meet the water, and which coast has high land behind it. */
public final class CliffPass implements RegionPass {

    /** Metres out from land that {@link RegionWork#coastCliff} carries on over the water. */
    private static final float SEAWARD = 112f;
    /** Metres from the shore from which land has room for mountains. */
    private static final float ROOM = 600f;
    /** Metres of way over land from there up to which a coast is backed by it, and from which it is not. */
    private static final double BACKED = 700, NOT_BACKED = 900;
    /** Metres that a step of 1 in {@link GridDistance#pathLength} is long. */
    private static final double STEP = RegionCoord.CELL_SIZE / 10.0;

    @Override
    public void run(RegionWork work, LandRules rules) {
        // 250 path units are 400 m, further than any cliff reaches
        int[] path = GridDistance.pathLength(findStarts(work, rules), work.land, RegionWork.SIZE, 250);

        for (int z = 0; z < RegionWork.SIZE; z++) {
            for (int x = 0; x < RegionWork.SIZE; x++) {
                int i = work.index(x, z);
                if (path[i] == Integer.MAX_VALUE) continue;
                double wx = work.worldX(x), wz = work.worldZ(z);
                double spread = path[i] * STEP;
                shape(work, rules, i, wx, wz, spread);
                work.coastCliff[i] = (float) coastCliff(rules, wx, wz, spread);
            }
        }
        findBacked(work);
        carryOverWater(work);
    }

    /** By the way over land and not the distance: an island just off a mountainous coast is no part of it. */
    private static void findBacked(RegionWork work) {
        boolean[] room = new boolean[work.land.length];
        for (int i = 0; i < room.length; i++) room[i] = work.land[i] && work.shore[i] >= ROOM;
        int[] path = GridDistance.pathLength(room, work.land, RegionWork.SIZE, (int) (NOT_BACKED / STEP));
        for (int i = 0; i < path.length; i++) {
            if (path[i] != Integer.MAX_VALUE) work.backed[i] = (float) smoothstep(NOT_BACKED, BACKED, path[i] * STEP);
        }
    }

    /** Cliffs stand out into the sea and the surface blends neighbouring cells, so the water near them needs it too. */
    private static void carryOverWater(RegionWork work) {
        for (int i = 0; i < work.land.length; i++) {
            if (work.land[i] || work.shore[i] > SEAWARD) continue;
            int land = work.nearestLand[i];
            if (land == GridDistance.NONE) continue;
            work.coastCliff[i] = work.coastCliff[land];
            work.backed[i] = work.backed[land];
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
        double rocky = smoothstep(-0.15, 0.45, rules.noise.at(NoiseLayer.ROCK, x, z));

        double strength = 0;
        if (rocky > 0) {
            double base = 110;
            if (!coastal) {
                double wetness = rules.wetness(x, z, work.humidity[i], work.shore[i]);
                base = 300 * (1 - 0.55 * smoothstep(0.5, 0.7, wetness));
            }
            double reach = base * rocky * (1 + 0.3 * fine);
            if (reach > 0) strength = clamp(1 - spread / reach, 0, 1);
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

    /** {@link RegionWork#coastCliff}: reaches further than any cliff and ignores what kind of coast this is. */
    private static double coastCliff(LandRules rules, double x, double z, double spread) {
        double near = clamp(1.3 - spread / 250, 0, 1);
        if (near == 0) return 0;
        double rocky = smoothstep(-0.6, 0.1, rules.noise.at(NoiseLayer.ROCK, x, z));
        double sea = smoothstep(0, 0.12, rules.noise.at(NoiseLayer.CLIFF_TYPE, x, z));
        return near * Math.max(rocky, 0.6 * sea);
    }
}
