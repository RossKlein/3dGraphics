package Ross.Modules.world.terrain.region;

import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.NoiseLayer;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/** Fills in land and water, shore distance, humidity, and which coast can be green. */
public final class CoastPass implements RegionPass {

    @Override
    public void run(RegionWork work, LandRules rules) {
        findLand(work, rules);
        measureShore(work);
        measureWater(work);
        classifyCoast(work, rules);
    }

    // ---- Land and water ---------------------------------------------------

    private static void findLand(RegionWork work, LandRules rules) {
        for (int z = 0; z < RegionWork.SIZE; z++) {
            for (int x = 0; x < RegionWork.SIZE; x++) {
                work.land[work.index(x, z)] = rules.isLand(work.worldX(x), work.worldZ(z));
            }
        }
    }

    private static void measureShore(RegionWork work) {
        int reach = (int) Math.ceil(RegionWork.MAX_SHORE / RegionCoord.CELL_SIZE);
        // Land cells look for water first, so that result is free to be collected before the second search
        shoreTowards(work, GridDistance.nearest(work.land, false, RegionWork.SIZE, reach), true);
        work.nearestLand = GridDistance.nearest(work.land, true, RegionWork.SIZE, reach);
        shoreTowards(work, work.nearestLand, false);
    }

    /** Sets the shore distance of the cells that are land, or of those that are water. */
    private static void shoreTowards(RegionWork work, int[] nearest, boolean onLand) {
        for (int i = 0; i < nearest.length; i++) {
            if (work.land[i] != onLand) continue;
            float shore = RegionWork.MAX_SHORE;
            int other = nearest[i];
            if (other != GridDistance.NONE) {
                int dx = other % RegionWork.SIZE - i % RegionWork.SIZE;
                int dz = other / RegionWork.SIZE - i / RegionWork.SIZE;
                double metres = RegionCoord.CELL_SIZE * Math.sqrt(dx * dx + dz * dz);
                shore = (float) Math.min(RegionWork.MAX_SHORE, metres);
            }
            work.shore[i] = shore;
        }
    }

    private static void measureWater(RegionWork work) {
        boolean[] wet = new boolean[work.land.length];
        for (int i = 0; i < wet.length; i++) wet[i] = !work.land[i];

        int[] count = GridDistance.countAround(wet, RegionWork.SIZE, 19);
        for (int i = 0; i < count.length; i++) work.water[i] = (float) (count[i] / 1521.0);
    }

    // ---- Coast ------------------------------------------------------------

    private static void classifyCoast(RegionWork work, LandRules rules) {
        HashNoise noise = rules.noise;
        for (int z = 0; z < RegionWork.SIZE; z++) {
            double wz = work.worldZ(z);
            for (int x = 0; x < RegionWork.SIZE; x++) {
                int i = work.index(x, z);
                double wx = work.worldX(x);
                // Water needs it too, for coral
                work.humidity[i] = (float) rules.humidity(wx, wz);
                if (!work.land[i]) continue;

                double shore = work.shore[i];
                // The noise stays well inside +-2, so land this far in cannot be coastal whatever it reads
                if (shore >= 340 || shore >= 200 + 70 * noise.at(NoiseLayer.COAST_WIDTH, wx, wz)) continue;
                work.coastal[i] = true;

                double open = smoothstep(-0.8, -0.2, noise.at(NoiseLayer.GREEN_COAST, wx, wz));
                if (work.water[i] >= 0.5 * open) continue;
                work.canBeGreen[i] = true;

                double beachWidth = 100 + 45 * noise.at(NoiseLayer.BEACH_WIDTH, wx, wz)
                                  + 12 * noise.at(NoiseLayer.BEACH_EDGE, wx, wz);
                work.green[i] = shore > beachWidth;
            }
        }
    }
}
