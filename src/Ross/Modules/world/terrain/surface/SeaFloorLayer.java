package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The bed of the sea: gentle swells of sand, and the humps that reefs have built. The corals themselves are placed on it. */
public final class SeaFloorLayer implements SurfaceLayer {

    /** Metres from one swell to the next, how high they are at most, and as a share of the depth. */
    private static final double SWELLS = 75, SWELL = 1.8, SWELL_SHARE = .12;
    /** The same of the humps of a reef. */
    private static final double HUMPS = 24, HUMP = 1.6;

    private final RockNoise noise;

    public SeaFloorLayer(RockNoise noise) {
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        double shore = point.shore;
        if (shore >= 0) return;

        double depth  = point.region.depth() * smoothstep(-2, 18, -shore);
        double uneven = Math.min(SWELL, SWELL_SHARE * depth) * noise.smooth(SEA_SWELLS, SWELLS, point.x, point.z, point.detail);
        double coral  = point.region.coral();
        if (coral > 0) uneven += coral * Math.min(HUMP, SWELL_SHARE * depth) * noise.smooth(REEF, HUMPS, point.x, point.z, point.detail);
        point.height = uneven - depth - 0.02;
    }
}
