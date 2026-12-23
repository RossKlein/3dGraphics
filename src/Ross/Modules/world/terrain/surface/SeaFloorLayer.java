package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The bed of the sea, with a bumpy top to the reefs. */
public final class SeaFloorLayer implements SurfaceLayer {

    private final RockNoise noise;

    public SeaFloorLayer(RockNoise noise) {
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        double shore = point.shore;
        if (shore >= 0) return;

        double floor = -point.region.depth() * smoothstep(-2, 18, -shore) - 0.02;
        double coral = point.region.coral();
        if (coral > 0) {
            // The region has reefs up to 2 m below the surface; this cuts hollows into them, down to 5 m
            double reef = -2 - 3 * (1 - smoothstep(-0.3, 0.5, noise.smooth(REEF, 14, point.x, point.z)));
            floor += coral * Math.min(0, reef - floor);
        }
        point.height = floor;
    }
}
