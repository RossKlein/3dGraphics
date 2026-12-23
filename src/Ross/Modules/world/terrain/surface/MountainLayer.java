package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.LandRules;

import static Ross.Modules.world.terrain.noise.Curves.clamp;
import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The shape of mountains: sharp ridges with spurs off them, stepped into terraces in places. */
public final class MountainLayer implements SurfaceLayer {

    /** Metres of height between one terrace and the next. */
    private static final double TERRACE = 38;
    /** Where in a step its riser is centred and how wide it is, as shares of the step. */
    private static final double RISER_MIDDLE = 0.66, RISER = 0.22;
    /** A wider riser than this would reach out of its step. */
    private static final double WIDEST_RISER = 0.68;
    /** Slope of the steeper ground being stepped, which needs the widest risers: metres of height per metre along. */
    private static final double SLOPE = 1.6;
    /** Metres that terraces lie below the plain height on average, which stays when they are too fine to show. */
    private static final double TERRACE_DROP = 0.128 * TERRACE;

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
        if (amount > 0) point.height += height(point.x, point.z, amount, point.detail);
    }

    /**
     * @param amount above 0 and at most 1: how much of a mountain this is
     * @return metres to add to the ground
     */
    private double height(double x, double z, double amount, Detail detail) {
        double wx = x + 60 * noise.smooth(MOUNTAIN_WARP_X, 420, x, z, detail)
                      + 14 * noise.smooth(MOUNTAIN_WARP_X_DETAIL, 110, x, z, detail);
        double wz = z + 60 * noise.smooth(MOUNTAIN_WARP_Z, 420, x, z, detail)
                      + 14 * noise.smooth(MOUNTAIN_WARP_Z_DETAIL, 110, x, z, detail);

        double ridge = 0.6 * noise.crease(RIDGES, 1150, 3, wx, wz, detail)
                     + 0.4 * noise.crease(SPURS, 380, 3, wx, wz, detail);
        double height = amount * (170 + 470 * Math.pow(ridge, 1.6));

        double terraced = 0.6 * smoothstep(0.08, 0.3, amount)
                * smoothstep(0, 0.6, noise.smooth(TERRACE_PATCHES, 500, x, z, detail));
        if (terraced > 0) height += (terraces(height, wx, wz, detail) - height) * terraced;
        return Math.max(0, height);
    }

    /**
     * The height in steps: mostly flat, then a steep rise. Each cell has its steps at other heights. Far apart points
     * get wider rises, and from some spacing on none at all.
     */
    private double terraces(double height, double x, double z, Detail detail) {
        // Two points to a riser, as a share of the step
        double needed = Math.max(RISER, 2 * detail.spacing * SLOPE / TERRACE);
        double gone = smoothstep(0.45, 0.9, needed);
        double faded = height - TERRACE_DROP;
        if (gone >= 1) return faded;

        double wide = Math.min(needed, WIDEST_RISER);
        // Written out for the usual width, as working it out would round differently
        double from = wide > RISER ? RISER_MIDDLE - wide / 2 : 0.55;

        double offset = noise.blendedCellValue(TERRACE_CELLS, 95, x, z, detail) * 22;
        double step = (height + offset) / TERRACE;
        double whole = Math.floor(step), part = step - whole;
        double stepped = (whole + clamp((part - from) / wide, 0, 1) * 0.8 + 0.2 * part) * TERRACE - offset;
        return gone > 0 ? stepped + (faded - stepped) * gone : stepped;
    }
}
