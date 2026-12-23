package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.LandRules;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/** The shape of mountains: ridges that run as chains of summits, with side ridges and gullies off them. */
public final class MountainLayer implements SurfaceLayer {

    /** Metres to either side over which a crest is rounded, or a ridge would be a kink that makes teeth. */
    private static final double CREST = 18;
    /** Degrees of slope from which a mountain shows bare rock, and from where on all of it is bare. */
    private static final double BARE_FROM = 30, BARE_ALL = 36;
    /** Degrees by which noise moves that border, so that it is ragged. */
    private static final double RAGGED = 7;
    /** Metres to either side over which slope and crest are measured, and how far a crest stands above that. */
    private static final double SIDE = 9, CREST_HIGH = 1.2, CREST_ALL = 3;
    /** Metres between the corners over which the amount of mountain is smoothed. */
    private static final double EDGE = 128;

    private final LandRules rules;
    private final RockNoise noise;

    public MountainLayer(LandRules rules, RockNoise noise) {
        this.rules = rules;
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        if (point.shore < 0) return;
        // No mountain stands within 450 m of the coast
        double amount = point.shore > 450 ? amount(point) : 0;
        point.mountain = amount;
        if (amount <= 0) return;
        double height = height(point.x, point.z, amount, point.detail);
        point.height += height;
        if (!point.probing) point.mountainRock = bare(point, amount, height);
    }

    /**
     * How bare the rock is, from how steep the mountain is here and whether this is a crest. The hills under it are
     * gentle, so they are left out.
     */
    private double bare(SurfacePoint point, double amount, double height) {
        double x = point.x, z = point.z, side = Math.max(SIDE, point.detail.spacing);
        double west = height(x - side, z, amount, point.detail), east = height(x + side, z, amount, point.detail);
        double north = height(x, z - side, amount, point.detail), south = height(x, z + side, amount, point.detail);
        double slope = Math.toDegrees(Math.atan(Math.hypot(east - west, south - north) / (2 * side)));
        double ragged = noise.smooth(RIM_EDGE, 31, x, z, point.detail)
                + 0.5 * noise.smooth(RIM_PATCHES, 11, x, z, point.detail);
        double steep = smoothstep(BARE_FROM, BARE_ALL, slope + RAGGED * ragged);
        double crest = smoothstep(CREST_HIGH, CREST_ALL, height - (west + east + north + south) / 4 + ragged);
        return Math.max(steep, crest) * smoothstep(0.02, 0.25, amount);
    }

    /**
     * {@link LandRules#mountain}, with its edge smoothed out: a spline over its values at the corners of a coarse grid,
     * or it would be a wall. The corners are kept, as neighbouring points share them.
     */
    private double amount(SurfacePoint point) {
        double gx = point.x / EDGE, gz = point.z / EDGE;
        long i = (long) Math.floor(gx), j = (long) Math.floor(gz);
        double[] corners = point.mountainCorners;
        if (i != point.mountainColumn || j != point.mountainRow) {
            point.mountainColumn = i;
            point.mountainRow = j;
            for (int b = 0, k = 0; b < 4; b++) {
                for (int a = 0; a < 4; a++, k++) {
                    // As far inland as can be: the shore is brought in at the point itself
                    corners[k] = rules.mountain((i + a - 1) * EDGE, (j + b - 1) * EDGE, Double.MAX_VALUE);
                }
            }
        }
        double fx = gx - i, fz = gz - j;
        double sum = 0;
        for (int b = 0; b < 4; b++) {
            double along = 0;
            for (int a = 0; a < 4; a++) along += weight(a, fx) * corners[b * 4 + a];
            sum += weight(b, fz) * along;
        }
        return sum * smoothstep(450, 1300, point.shore);
    }

    /** The share of corner {@code k} of a cubic spline, {@code t} of the way from corner 1 to corner 2. */
    private static double weight(int k, double t) {
        double s = 1 - t;
        return switch (k) {
            case 0 -> s * s * s / 6;
            case 1 -> (3 * t * t * t - 6 * t * t + 4) / 6;
            case 2 -> (3 * s * s * s - 6 * s * s + 4) / 6;
            default -> t * t * t / 6;
        };
    }

    /**
     * @param amount above 0 and at most 1: how much of a mountain this is
     * @return metres to add to the ground
     */
    private double height(double x, double z, double amount, Detail detail) {
        double wx = x + 10 * noise.smooth(MOUNTAIN_WARP_X, 420, x, z, detail)
                      + 5 * noise.smooth(MOUNTAIN_WARP_X_DETAIL, 110, x, z, detail);
        double wz = z + 10 * noise.smooth(MOUNTAIN_WARP_Z, 420, x, z, detail)
                      + 5 * noise.smooth(MOUNTAIN_WARP_Z_DETAIL, 110, x, z, detail);

        // The mass of the mountain, broad enough that its flanks stay mostly under about 70 degrees
        double ridge = 0.7 * noise.crease(RIDGES, 1300, 2, wx, wz, CREST, detail)
                     + 0.3 * noise.crease(SPURS, 550, 2, wx, wz, CREST, detail);
        double height = amount * (180 + 290 * Math.pow(ridge, 1.2));

        // Everything down to what rocks can add. Strongest on the ridges, which leaves the valleys calmer
        double high = amount * (0.5 + 0.5 * smoothstep(0.2, 0.8, ridge));
        double spurs = noise.crease(SIDE_SPURS, 400, 1, wx, wz, CREST, detail);
        double gullies = noise.crease(SIDE_GULLIES, 190, 1, wx, wz, CREST, detail);
        // Walls on one side of a massif, gentler flanks on another
        double steep = 1 + 0.3 * noise.smooth(FLANKS, 600, wx, wz, detail);
        // Lifts some summits and sinks saddles between them
        double summit = noise.smooth(SUMMITS, 330, wx, wz, detail);
        height += high * (steep * (160 * (spurs - 0.45) + 60 * (gullies - 0.45)) + 35 * summit);

        return Math.max(0, height);
    }
}
