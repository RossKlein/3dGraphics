package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.NoiseLayer;
import Ross.Modules.world.terrain.noise.RockNoise;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The height of dry ground without its mountains and cliffs: hills, flatter near the sea, with a gentle roll. */
public final class HillLayer implements SurfaceLayer {

    private final HashNoise land;
    private final RockNoise noise;

    public HillLayer(HashNoise land, RockNoise noise) {
        this.land = land;
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        if (point.shore >= 0) point.height = height(point.x, point.z, point.shore, point.detail);
    }

    /** Metres above the sea, on land so many metres from the shore. */
    double height(double x, double z, double shore, Detail detail) {
        double base = (1 - Math.exp(-shore / 900)) * (90 + 75 * land.at(NoiseLayer.HILLS, x, z));
        // Flatter near the sea
        base *= 1 - 0.55 * smoothstep(200, 40, shore);

        double roll = smoothstep(60, 260, shore);
        if (roll > 0) {
            base += roll * (5 * noise.smooth(ROLL, 170, x, z, detail)
                    + 2 * noise.smooth(ROLL_DETAIL, 60, x, z, detail));
        }
        return base;
    }
}
