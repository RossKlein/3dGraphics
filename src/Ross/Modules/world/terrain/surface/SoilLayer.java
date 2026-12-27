package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.Biome;
import Ross.Modules.world.terrain.region.Region;

import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The kind of ground, which follows the biome, the height and the cliffs, and the dampness of the climate. */
public final class SoilLayer implements SurfaceLayer {

    /** Metres above the sea at which dunes end, and by how much that differs. */
    private static final double DUNES_END = 13, DUNES_STRAY = 3;
    /** Metres from the water that a beach of gravel is wide, behind which there is sand again, and by how much that differs. */
    private static final double BELT = 46, BELT_STRAY = 24;
    /** Metres of water down to which the gravel goes on, and by how much that differs. */
    private static final double SHALLOWS = 4.5, SHALLOWS_STRAY = 2.5;
    /** How far noise of two sizes, in metres, shifts the ends of it, as a share of what is around. */
    private static final double FRAYED = 36, FRAY = .28, FRAYED_FINE = 12, FRAY_FINE = .12;

    private final RockNoise noise;

    public SoilLayer(RockNoise noise) {
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        // A little noise, or the change of stone would follow a contour of the region's values
        double damp = point.region.damp() + 0.07 * noise.smooth(DAMP, 170, point.x, point.z, point.detail);
        point.damp = Math.max(0, Math.min(1, damp));
        point.type = type(point);
        point.soil = point.type.mean(point.damp, 1);
    }

    private GroundType type(SurfacePoint point) {
        double x = point.x, z = point.z, height = point.height;
        // Nothing but sand and gravel lies under water, so no cell need be looked up there
        if (height < 0.3) {
            boolean shallow = height > -SHALLOWS - SHALLOWS_STRAY
                    && height > -SHALLOWS + SHALLOWS_STRAY * noise.smooth(SHINGLE, 60, x, z, point.detail);
            return shallow && shingly(point) ? GroundType.ROCKY_BEACH : GroundType.WET_SAND;
        }

        // Looked up a little to the side, so that biomes do not meet along the cell grid. The finer noise breaks up
        // what the broad one alone would leave straight.
        double sx = x + 11 * noise.smooth(SOIL_X, 40, x, z, point.detail)
                      + 6 * noise.smooth(SOIL_BEND_X, 13, x, z, point.detail);
        double sz = z + 11 * noise.smooth(SOIL_Z, 40, x, z, point.detail)
                      + 6 * noise.smooth(SOIL_BEND_Z, 13, x, z, point.detail);
        Biome biome = point.region.biomeNear(sx, sz);
        if (biome == Biome.WATER) return GroundType.WET_SAND;

        // In front of a cliff line lies beach, whatever grows behind it
        boolean low = height > 0.3 && height < 12;
        if (point.beforeCliff && low
                && (biome == Biome.COAST_GRASS || biome == Biome.DRY_SCRUB)) {
            return shingly(point) ? GroundType.ROCKY_BEACH : GroundType.SAND;
        }
        if (biome == Biome.SAND || biome == Biome.ROCKY_BEACH) {
            // And no beach lies on top of one
            if (height > 14) return GroundType.COAST_GRASS;
            // Gravel lies along the water, not over the whole of a beach: behind it is sand with dune grass
            boolean near = point.shore < BELT + BELT_STRAY * noise.smooth(SHINGLE, 60, x, z, point.detail);
            if (near && shingly(point)) return GroundType.ROCKY_BEACH;
            return near || biome == Biome.SAND ? GroundType.SAND : GroundType.DUNES;
        }
        // Behind beaches the coast is dunes; on sea cliffs, and further up, grass
        if (biome == Biome.COAST_GRASS && (point.region.flagsNear(sx, sz) & Region.SEA_CLIFF) == 0
                && height < DUNES_END + DUNES_STRAY * noise.smooth(SOIL_X, 40, z, x, point.detail)) return GroundType.DUNES;
        return GroundType.of(biome);
    }

    /** Whether the beach here, or the sea floor before it, is of gravel. */
    private boolean shingly(SurfacePoint point) {
        double around = point.region.shingle();
        if (around <= .5 - FRAY - FRAY_FINE) return false;
        return around + FRAY * noise.smooth(SHINGLE_EDGE, FRAYED, point.x, point.z, point.detail)
                + FRAY_FINE * noise.smooth(SHINGLE, FRAYED_FINE, point.x, point.z, point.detail) > .5;
    }
}
