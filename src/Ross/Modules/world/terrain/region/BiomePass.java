package Ross.Modules.world.terrain.region;

import Ross.Modules.world.terrain.noise.NoiseLayer;

/** Fills in biomes, wetness and rough height, and mountains added to the cliff strength. */
public final class BiomePass implements RegionPass {

    /** Of the noise of rocky beaches: from where on they are. Raise for fewer. */
    private static final double SHINGLY = .52;

    @Override
    public void run(RegionWork work, LandRules rules) {
        for (int z = 0; z < RegionWork.SIZE; z++) {
            double wz = work.worldZ(z);
            for (int x = 0; x < RegionWork.SIZE; x++) {
                int i = work.index(x, z);
                // Water keeps the zeros it starts with.
                if (!work.land[i]) {
                    work.biome[i] = (byte) Biome.WATER.ordinal();
                    continue;
                }

                double wx = work.worldX(x);
                if (work.coastal[i]) work.biome[i] = (byte) coastalBiome(work, rules, i, wx, wz).ordinal();
                if (!RegionWork.inRegion(x, z)) continue;

                double shore    = work.shore[i];
                double wetness  = rules.wetness(wx, wz, work.humidity[i], shore);
                double mountain = rules.mountain(wx, wz, shore);

                work.wetness[i] = (float) wetness;
                // Must come before the mountains join the cliff strength: they have their own share of the height.
                work.height[i]  = (float) (rules.roughHeight(wx, wz, shore, mountain, work.cliff[i])
                        + work.backed[i] * rules.tableland(wx, wz, shore));

                if (work.coastal[i]) continue;
                work.biome[i] = (byte) rules.inlandBiome(wx, wz, shore, wetness, mountain).ordinal();
                if (mountain > 0.12) {
                    work.cliff[i] = (float) Math.max(work.cliff[i], mountain);
                    work.flags[i] |= Region.INLAND_CLIFF;
                }
            }
        }
    }

    // ---- Coast ------------------------------------------------------------

    /** Green ground behind beaches and on sea cliffs, beach everywhere else. */
    private static Biome coastalBiome(RegionWork work, LandRules rules, int i, double x, double z) {
        if (work.green[i] || (work.flags[i] & Region.SEA_CLIFF) != 0) {
            return work.humidity[i] < 0.27 ? Biome.DRY_SCRUB : Biome.COAST_GRASS;
        }
        // mostly by the smaller noise, for coves of gravel rather than whole coasts
        double rockiness = 0.55 * rules.noise.at(NoiseLayer.ROCK, x, z)
                + 0.75 * rules.noise.at(NoiseLayer.ROCKY_BEACH, x, z)
                + 0.08 * rules.noise.at(NoiseLayer.FINE, x, z);
        return rockiness > SHINGLY ? Biome.ROCKY_BEACH : Biome.SAND;
    }
}
