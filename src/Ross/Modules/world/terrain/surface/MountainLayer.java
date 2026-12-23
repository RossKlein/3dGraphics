package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.LandRules;

import static Ross.Modules.world.terrain.noise.Curves.clamp;
import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The shape of mountains: sharp ridges with spurs off them, stepped into terraces in places. */
public final class MountainLayer implements SurfaceLayer {

    /** Metres of height between one terrace and the next. */
    private static final double TERRACE = 38;

    private final LandRules rules;
    private final RockNoise noise;

    public MountainLayer(LandRules rules, RockNoise noise) {
        this.rules = rules;
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        if (point.shore < 0) return;
        double amount = rules.mountain(point.x, point.z, point.shore);
        if (amount > 0) point.height += height(point.x, point.z, amount, point.cell);
    }

    /**
     * @param amount above 0 and at most 1: how much of a mountain this is
     * @param cell   scratch space
     * @return metres to add to the ground
     */
    private double height(double x, double z, double amount, RockNoise.Cell cell) {
        double wx = x + 60 * noise.smooth(MOUNTAIN_WARP_X, 420, x, z)
                      + 14 * noise.smooth(MOUNTAIN_WARP_X_DETAIL, 110, x, z);
        double wz = z + 60 * noise.smooth(MOUNTAIN_WARP_Z, 420, x, z)
                      + 14 * noise.smooth(MOUNTAIN_WARP_Z_DETAIL, 110, x, z);

        double ridge = 0.6 * noise.crease(RIDGES, 1150, 3, wx, wz) + 0.4 * noise.crease(SPURS, 380, 3, wx, wz);
        double height = amount * (170 + 470 * Math.pow(ridge, 1.6));

        double terraced = 0.6 * smoothstep(0.08, 0.3, amount)
                * smoothstep(0, 0.6, noise.smooth(TERRACE_PATCHES, 500, x, z));
        if (terraced > 0) height += (terraces(height, wx, wz, cell) - height) * terraced;
        return Math.max(0, height);
    }

    /** The height in steps: mostly flat, then a steep rise. Each cell has its steps at other heights. */
    private double terraces(double height, double x, double z, RockNoise.Cell cell) {
        noise.nearestCell(TERRACE_CELLS, 95, x, z, cell);
        double offset = cell.value * 22;
        double step = (height + offset) / TERRACE;
        double whole = Math.floor(step), part = step - whole;
        return (whole + clamp((part - 0.55) / 0.22, 0, 1) * 0.8 + 0.2 * part) * TERRACE - offset;
    }
}
