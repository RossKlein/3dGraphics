package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.RockNoise;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The bed of the sea, with a bumpy top to the reefs. */
public final class SeaFloorLayer implements SurfaceLayer {

    /** The measured average of a reef's hollows, as a share of their full depth. */
    private static final double HOLLOW_AVERAGE = 0.554;
    /** For noise that is not to fade: what is made of it fades instead. */
    private static final Detail EXACT = new Detail(0);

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
            double reef = -2 - 3 * hollow(point);
            floor += coral * Math.min(0, reef - floor);
        }
        point.height = floor;
    }

    /** 0 to 1: how deep the reef is cut here. Faded here, as the faded noise would not give the average depth. */
    private double hollow(SurfacePoint point) {
        if (point.detail.shown(14) == 0) return HOLLOW_AVERAGE;
        double hollow = 1 - smoothstep(-0.3, 0.5, noise.smooth(REEF, 14, point.x, point.z, EXACT));
        return point.detail.fade(hollow, HOLLOW_AVERAGE, 14);
    }
}
