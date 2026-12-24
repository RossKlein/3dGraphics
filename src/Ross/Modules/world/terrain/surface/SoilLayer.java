package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.NoiseLayer;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.Region;

import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The kind of ground, which follows the biome, the height and the cliffs, and the dampness of the climate. */
public final class SoilLayer implements SurfaceLayer {

    private final HashNoise land;
    private final RockNoise noise;

    public SoilLayer(HashNoise land, RockNoise noise) {
        this.land = land;
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        // A little noise, or the change of stone would follow a contour of the region's values
        double damp = point.region.damp() + 0.07 * noise.smooth(DAMP, 170, point.x, point.z, point.detail);
        point.damp = Math.max(0, Math.min(1, damp));
        point.type = type(point);
        point.soil = point.type.mean(point.damp);
    }

    private GroundType type(SurfacePoint point) {
        double x = point.x, z = point.z, height = point.height;
        boolean wet = height < 0.3;
        boolean reefDepth = height <= -2 && height >= -9;
        // Nothing else lies under water, so no cell need be looked up there
        if (wet && !reefDepth) return GroundType.WET_SAND;

        // Looked up a little to the side, so that biomes do not meet along the cell grid. The finer noise breaks up
        // what the broad one alone would leave straight.
        double sx = x + 11 * noise.smooth(SOIL_X, 40, x, z, point.detail)
                      + 6 * noise.smooth(SOIL_BEND_X, 13, x, z, point.detail);
        double sz = z + 11 * noise.smooth(SOIL_Z, 40, x, z, point.detail)
                      + 6 * noise.smooth(SOIL_BEND_Z, 13, x, z, point.detail);
        Biome biome = point.region.biomeNear(sx, sz);
        if (wet || biome == Biome.WATER) {
            return reefDepth && (point.region.flagsNear(sx, sz) & Region.CORAL) != 0
                    ? GroundType.CORAL : GroundType.WET_SAND;
        }

        // In front of a cliff line lies beach, whatever grows behind it
        boolean low = height > 0.3 && height < 12;
        if (point.beforeCliff && low
                && (biome == Biome.COAST_GRASS || biome == Biome.DRY_SCRUB)) {
            return land.at(NoiseLayer.ROCK, x, z) > 0.2 ? GroundType.ROCKY_BEACH : GroundType.SAND;
        }
        // And no beach lies on top of one
        if ((biome == Biome.SAND || biome == Biome.ROCKY_BEACH) && height > 14) return GroundType.COAST_GRASS;
        return GroundType.of(biome);
    }
}
