package Ross.Modules.world.region;

/**
 * The terrain rules that need only a position and what is already known about it, such as the distance to the shore.
 * They work at any grid spacing, so everything that asks about the same spot gets the same answer.
 *
 * <p>{@code x} and {@code z} are always world positions in metres.
 */
public final class LandRules {

    /** Raw layers, for rules that belong to a single pass. */
    final HashNoise noise;

    public LandRules(HashNoise noise) {
        this.noise = noise;
    }

    /** Large-scale land shape: higher towards the middle of land masses. */
    double continent(double x, double z) {
        return noise.at(NoiseLayer.CONTINENT, x, z) + 0.1;
    }

    boolean isLand(double x, double z) {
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

    double humidity(double x, double z) {
        double inland = smoothstep(0.05, 0.6, continent(x, z));
        return 0.5 + 0.45 * noise.at(NoiseLayer.HUMIDITY, x, z) + 0.3 * (inland - 0.5);
    }

    /** Humidity including the effect of being inland. */
    double wetness(double x, double z, double humidity, double shoreIn) {
        double wetness = humidity + 0.05;
        double away = smoothstep(150, 700, shoreIn);
        if (away > 0) wetness += away * (0.25 + 0.3 * noise.at(NoiseLayer.WETNESS, x, z));
        return wetness;
    }

    /** 0 to 1: how much of a mountain this is. */
    public double mountain(double x, double z, double shoreIn) {
        if (shoreIn <= 450) return 0;
        double peaks = 0.85 * noise.at(NoiseLayer.MOUNTAIN, x, z)
                     + 0.2  * noise.at(NoiseLayer.ROCK, x, z)
                     + 0.1  * noise.at(NoiseLayer.MOUNTAIN_EDGE, x, z)
                     + 0.04 * noise.at(NoiseLayer.FINE, x, z);
        return smoothstep(0.2, 0.68, peaks) * smoothstep(450, 1300, shoreIn);
    }

    /** Rough height above sea level in metres. {@code cliff} is the coastal cliff strength, without mountains. */
    double roughHeight(double x, double z, double shoreIn, double mountain, double cliff) {
        double rise = 1 - Math.exp(-shoreIn / 900);
        return rise * (90 + 75 * noise.at(NoiseLayer.HILLS, x, z)) + 460 * mountain + 45 * cliff;
    }

    /** Biome of land that is not coastal. */
    Biome inlandBiome(double x, double z, double shoreIn, double wetness, double mountain) {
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

    // ---- Maths shared with the surface ------------------------------------

    /** The spec's {@code ss(a, b, x)}: 0 below a, 1 above b, smooth between. */
    public static double smoothstep(double a, double b, double x) {
        double t = clamp((x - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
