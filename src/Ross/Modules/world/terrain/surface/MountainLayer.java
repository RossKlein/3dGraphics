package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.LandRules;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/**
 * The shape of mountains: ridges that run as chains of summits, with side ridges and gullies off them, cut into large
 * flat faces by {@link MountainFacets}. Also says how high the tableland is that is left of them at the coast.
 */
public final class MountainLayer implements SurfaceLayer {

    /** Metres to either side over which a crest of the mass is rounded. */
    private static final double CREST = 18;
    /** Degrees of slope from which a mountain shows bare rock, and from where on all of it is bare. */
    private static final double BARE_FROM = 34, BARE_ALL = 39;
    /** Degrees by which that border is lower high up, where little soil holds, and the heights between which it falls. */
    private static final double THIN = 14, THIN_FROM = 120, THIN_ALL = 380;
    /**
     * Where the ground around is gentle, soil holds at any height and reaches this many degrees steeper: grass spreads
     * from a level top over its shoulders, and a wall stays bare. The degrees are of the slope around, from which on
     * there is less of that, and none.
     */
    private static final double SPREAD = 11, GENTLE_ALL = 28, GENTLE_NONE = 41;
    /** Degrees by which noise moves that border, so that it is ragged but still follows the faces. */
    private static final double RAGGED = 4;
    /** The corners of the faces are the same for every spacing, so the mass is read at the finest one. */
    private static final Detail FINE = new Detail(1);
    /** Metres between the corners over which the amount of mountain is smoothed. */
    private static final double EDGE = 128;

    private final LandRules rules;
    private final RockNoise noise;
    private final MountainFeatures features;

    public MountainLayer(LandRules rules, RockNoise noise) {
        this.rules = rules;
        this.noise = noise;
        this.features = new MountainFeatures(noise, this::whole);
    }

    @Override
    public void apply(SurfacePoint point) {
        if (point.shore <= -CliffLayer.REACH_TO_SEA) return;
        double whole = whole(point, point.x, point.z);
        point.table = rules.tableland(point.x, point.z, point.shore, whole);
        if (point.table > 0) point.table *= point.region.backed();
        // No mountain itself stands near the coast. The edge of the whole is smoothed out, or it would be a wall
        double amount = whole * smoothstep(LandRules.MOUNTAIN_FROM, LandRules.MOUNTAIN_FULL, point.shore);
        point.mountain = amount;
        if (amount <= 0) return;
        if (point.facets == null) point.facets = new MountainFacets(noise, this::mass, point.detail);
        MountainFacets facets = point.facets;
        facets.moveTo(point.x, point.z);
        double height = amount * facets.height, steepness = amount * facets.steepness;
        point.height += height;
        double grown = features.apply(point, amount, height);
        point.mountainRock = bare(point, amount, height, steepness) * (1 - grown);
    }

    /**
     * How bare the rock is, from how steep the face is here and how gentle the ground around. The hills under it are
     * gentle, so they are left out.
     */
    private double bare(SurfacePoint point, double amount, double height, double steepness) {
        double x = point.x, z = point.z;
        double ragged = noise.smooth(RIM_EDGE, 31, x, z, point.detail)
                + 0.5 * noise.smooth(RIM_PATCHES, 11, x, z, point.detail);
        double slope = Math.toDegrees(Math.atan(steepness)) + RAGGED * ragged;
        double thin = THIN * smoothstep(THIN_FROM, THIN_ALL, height);
        // What is around can only matter between the two
        if (slope <= BARE_FROM - thin) return 0;
        if (slope >= BARE_ALL + SPREAD) return smoothstep(0.02, 0.25, amount);
        double around = Math.toDegrees(Math.atan(amount * point.facets.steepnessAround(x, z)));
        double gentle = 1 - smoothstep(GENTLE_ALL, GENTLE_NONE, around);
        double later = SPREAD * gentle - thin * (1 - gentle);
        return smoothstep(BARE_FROM + later, BARE_ALL + later, slope) * smoothstep(0.02, 0.25, amount);
    }

    /**
     * {@link LandRules#mountain} at any place, as if it were far from the shore: a spline over its values at the corners
     * of a coarse grid. The corners are kept, as neighbouring points share them.
     */
    private double whole(SurfacePoint point, double x, double z) {
        double gx = x / EDGE, gz = z / EDGE;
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
            for (int a = 0; a < 4; a++) along += MountainFacets.weight(a, fx) * corners[b * 4 + a];
            sum += MountainFacets.weight(b, fz) * along;
        }
        return sum;
    }

    /** The smooth mountain of amount 1 that the faces are cut from, in metres above its foot. */
    private double mass(double x, double z) {
        Detail detail = FINE;
        double wx = x + 10 * noise.smooth(MOUNTAIN_WARP_X, 420, x, z, detail)
                      + 5 * noise.smooth(MOUNTAIN_WARP_X_DETAIL, 110, x, z, detail);
        double wz = z + 10 * noise.smooth(MOUNTAIN_WARP_Z, 420, x, z, detail)
                      + 5 * noise.smooth(MOUNTAIN_WARP_Z_DETAIL, 110, x, z, detail);

        // The mass of the mountain, broad enough that its flanks stay mostly under about 70 degrees
        double ridge = 0.7 * noise.crease(RIDGES, 1300, 2, wx, wz, CREST, detail)
                     + 0.3 * noise.crease(SPURS, 550, 2, wx, wz, CREST, detail);
        double height = 150 + 430 * Math.pow(ridge, 1.5);

        // Everything down to what rocks can add. Strongest on the ridges, which leaves the valleys calmer
        double high = 0.5 + 0.5 * smoothstep(0.2, 0.8, ridge);
        double spurs = noise.crease(SIDE_SPURS, 400, 1, wx, wz, CREST, detail);
        double gullies = noise.crease(SIDE_GULLIES, 190, 1, wx, wz, CREST, detail);
        // Walls on one side of a massif, gentler flanks on another
        double steep = 1 + 0.3 * noise.smooth(FLANKS, 600, wx, wz, detail);
        // Lifts some summits and sinks saddles between them
        double summit = noise.smooth(SUMMITS, 330, wx, wz, detail);
        height += high * (steep * (280 * (spurs - 0.45) + 110 * (gullies - 0.45)) + 70 * summit);

        return Math.max(0, height);
    }
}
