package Ross.Modules.world.terrain.region;

import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.NoiseLayer;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * The terrain rules that need only a position and what is already known about it, such as the distance to the shore.
 * They work at any grid spacing, so everything that asks about the same spot gets the same answer.
 *
 * <p>{@code x} and {@code z} are always world positions in metres.
 */
public final class LandRules {

    /** Of the noise of mountains: from where the ground rises to one, and where it is a whole one. Raise for fewer. */
    private static final double RISING = 0.43, SUMMIT = 0.86;

    /** Metres from the shore from which a mountain rises, and from where on it is whole. */
    public static final double MOUNTAIN_FROM = 450, MOUNTAIN_FULL = 1300;
    /** Of a mountain that reaches the coast: how much of one it must be for a tableland there, and for one of full height. */
    private static final double TABLE_FROM = 0.06, TABLE_FULL = 0.4;
    /** Metres that a tableland of full height is high, and by how much that differs from one to the next. */
    private static final double TABLE = 125, TABLE_STRAY = 30;

    /** Raw layers, for rules that belong to a single pass. */
    final HashNoise noise;

    public LandRules(HashNoise noise) {
        this.noise = noise;
    }

    /** Large-scale land shape: higher towards the middle of land masses. */
    double continent(double x, double z) {
        return noise.at(NoiseLayer.CONTINENT, x, z) + 0.1;
    }

    public boolean isLand(double x, double z) {
        double c = continent(x, z);
        // Finer detail can only flip cells near the coast, so it is not read further out
        if (Math.abs(c) <= 0.48) {
            c += 0.22 * noise.at(NoiseLayer.BAYS, x, z);
            if (Math.abs(c) <= 0.26) {
                c += 0.20 * noise.at(NoiseLayer.HEADLANDS, x, z);
                if (Math.abs(c) <= 0.06) c += 0.06 * noise.at(NoiseLayer.COAST_EDGE, x, z);
            }
        }
        return c > 0;
    }

    public double humidity(double x, double z) {
        double inland = smoothstep(0.05, 0.6, continent(x, z));
        return 0.5 + 0.45 * noise.at(NoiseLayer.HUMIDITY, x, z) + 0.3 * (inland - 0.5);
    }

    /** Humidity including the effect of being inland. */
    public double wetness(double x, double z, double humidity, double shoreIn) {
        double wetness = humidity + 0.05;
        double away = smoothstep(150, 700, shoreIn);
        if (away > 0) wetness += away * (0.25 + 0.3 * noise.at(NoiseLayer.WETNESS, x, z));
        return wetness;
    }

    /** 0 to 1: how much of a mountain this is. */
    public double mountain(double x, double z, double shoreIn) {
        if (shoreIn <= MOUNTAIN_FROM) return 0;
        double peaks = 0.85 * noise.at(NoiseLayer.MOUNTAIN, x, z)
                     + 0.2  * noise.at(NoiseLayer.ROCK, x, z)
                     + 0.1  * noise.at(NoiseLayer.MOUNTAIN_EDGE, x, z)
                     + 0.04 * noise.at(NoiseLayer.FINE, x, z);
        return smoothstep(RISING, SUMMIT, peaks) * smoothstep(MOUNTAIN_FROM, MOUNTAIN_FULL, shoreIn);
    }

    /**
     * Metres of the flat high land that a mountain is cut down to where it reaches the coast. It ends in a cliff at the water, see
     * {@code CliffLayer}, and gives way inland to the mountain itself. To be taken times {@link Region#backed}.
     *
     * @param whole how much of a mountain it would be far from the shore
     */
    public double tableland(double x, double z, double shoreIn, double whole) {
        if (whole <= TABLE_FROM || shoreIn >= MOUNTAIN_FULL) return 0;
        return (TABLE + TABLE_STRAY * noise.at(NoiseLayer.TABLELAND, x, z)) * smoothstep(TABLE_FROM, TABLE_FULL, whole)
                * (1 - smoothstep(MOUNTAIN_FROM, MOUNTAIN_FULL, shoreIn));
    }

    /** The same for passes that have not worked out the mountain. */
    public double tableland(double x, double z, double shoreIn) {
        return shoreIn >= MOUNTAIN_FULL ? 0 : tableland(x, z, shoreIn, mountain(x, z, Double.MAX_VALUE));
    }
    /** Rough height above sea level in metres. {@code cliff} is the coastal cliff strength, without mountains. */
    public double roughHeight(double x, double z, double shoreIn, double mountain, double cliff) {
        double rise = 1 - Math.exp(-shoreIn / 900);
        return rise * (90 + 75 * noise.at(NoiseLayer.HILLS, x, z)) + 460 * mountain + 45 * cliff;
    }

    /** Biome of land that is not coastal. */
    public Biome inlandBiome(double x, double z, double shoreIn, double wetness, double mountain) {
        if (wetness < 0.29) return Biome.DRY_SCRUB;
        if (wetness < 0.6) return Biome.GRASSLAND;
        if (mountain > 0.33) return Biome.CLOUD_FOREST;

        double jungle = wetness + 0.16 * noise.at(NoiseLayer.JUNGLE, x, z);
        if (mountain < 0.03 && shoreIn > 300 && jungle > 0.72) {
            double basin = noise.at(NoiseLayer.HILLS, x, z)
                         + 0.22 * noise.at(NoiseLayer.BASIN_EDGE, x, z)
                         + 0.07 * noise.at(NoiseLayer.FINE, x, z);
            if (basin < -0.15) return Biome.SWAMP_FOREST;
        }

        double clearing = noise.at(NoiseLayer.CLEARING, x, z) + 0.12 * noise.at(NoiseLayer.FINE, x, z);
        if (clearing > 0.76) return Biome.CLEARING;
        return jungle < 0.8 ? Biome.LIGHT_CANOPY : Biome.DENSE_JUNGLE;
    }
}
