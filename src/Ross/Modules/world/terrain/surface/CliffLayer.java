package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.Detail;
import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.NoiseLayer;
import Ross.Modules.world.terrain.noise.RockNoise;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/**
 * The coastal cliffs: where the cliff line runs, and the shape of the bank behind it and of its rim.
 *
 * <p>The ground is a grid of heights, which cannot hold a sheer wall or a sharp edge without turning them into saw
 * teeth. So a cliff here is a smooth bank, at most about 70 degrees, for rocks to stand on. It is one of four
 * characters or a blend of them: sheer, ribbed, stepped or craggy. Distances in here are mostly metres behind the foot
 * of the bank, negative in front of it.
 */
public final class CliffLayer implements SurfaceLayer {

    /** Metres out to sea beyond which no cliff reaches. */
    static final double REACH_TO_SEA = 70;

    /** Lower cliffs than this are left out, and they are complete from the second height on. */
    private static final double LOWEST = 1.5, COMPLETE = 5;
    /** Metres behind the rim after which its height no longer varies. */
    private static final double RELIEF_REACH = 80;
    /** Metres behind the rim after which no bare rock shows. */
    private static final double BARE_REACH = 40;
    /** Metres that bare rock reaches back from the rim in the deepest of its bays into the ground behind. */
    private static final double BAYS = 24;
    /** How far the blocks of the outline reach into each other; lower makes their sides steeper. */
    private static final double HEADLAND_SOFTNESS = 0.45, BUTTRESS_SOFTNESS = 0.5;
    /** Metres to either side over which the crests of ribs and gullies are rounded. */
    private static final double CREST = 8;

    /**
     * The profile of each character: the steepest slope, and how fast the slope may change at the foot and at the rim,
     * per metre.
     */
    private static final Profile SHEER = new Profile(2.5, 0.16, 0.14), RIBBED = new Profile(2.2, 0.16, 0.06),
            STEPPED = new Profile(2.3, 0.18, 0.16), CRAGGY = new Profile(1.25, 0.12, 0.04);

    private record Profile(double slope, double foot, double rim) { }

    /** The cliff at one point, and the scratch space to work it out. Each thread needs its own. */
    static final class Shape {
        /** Metres the cliff raises the ground. */
        double rise;
        /** 0 to 1: how bare the rock is. */
        double rock;
        /** 0 at the foot of the bank to 1 at its top. */
        double face;
        /** In front of a cliff line. */
        boolean front;
        /** 0 to 1: how much a cliff that stands in the water replaces the sea floor. */
        double overWater;

        /** How fine the ground can be here. */
        private Detail detail;
        /** How much of each character this stretch has; together 1. */
        private double sheer, ribbed, stepped, craggy;
        /** The position bent out of shape, so that nothing runs straight. */
        private double warpedX, warpedZ;
        /** The values of the two sizes of block that the coast is made of. */
        private double headland, buttress;
        /** Metres behind the foot at which the profile last worked out ends. */
        private double end;

        /** No cliff. */
        void clear() {
            rise = 0;
            rock = 0;
            face = 0;
            front = false;
            overWater = 0;
        }
    }

    private final HashNoise land;
    private final RockNoise noise;

    public CliffLayer(HashNoise land, RockNoise noise) {
        this.land = land;
        this.noise = noise;
    }

    @Override
    public void apply(SurfacePoint point) {
        double strength = point.shore > -REACH_TO_SEA ? point.region.coastCliff() : 0;
        if (strength <= 0) return;

        Shape face = point.cliff;
        shape(point.x, point.z, point.shore, strength, point.detail, face);
        // A cliff may stand out into the water, and its bank then rises from the sea floor
        if (point.shore < 0) point.height *= 1 - face.overWater;
        point.height += face.rise;

        point.rock = face.rock;
        // Sand runs a little way up the foot of the bank, so that where rock ends low down, sand shows and not grass
        point.beforeCliff = face.front || face.face > 0 && face.face < 0.08;
    }

    /**
     * @param shore    metres to the coastline, negative in water
     * @param strength how strongly a cliff stands here, above 0 and at most 1
     * @param detail   how fine the ground can be
     * @param p        cleared, then filled
     */
    void shape(double x, double z, double shore, double strength, Detail detail, Shape p) {
        p.clear();
        p.detail = detail;
        chooseCharacter(x, z, p);
        double height = height(x, z, strength, p);
        if (height <= LOWEST) return;

        warp(x, z, p);
        p.headland = noise.blocks(HEADLAND_CELLS, 150, p.warpedX + 400, p.warpedZ - 250, HEADLAND_SOFTNESS, detail);
        p.buttress = noise.blocks(BUTTRESS_CELLS, 58, p.warpedX, p.warpedZ, BUTTRESS_SOFTNESS, detail);

        double u = behindFoot(x, z, shore, p);
        p.front = u < 0;
        wall(x, z, u, height, p);

        // Where a cliff runs out it fades, or its last metre and a half would be a step across open ground
        double presence = smoothstep(LOWEST, COMPLETE, height);
        p.rise *= presence;
        p.rock *= presence;
        p.overWater = presence * p.face;
    }

    // ---- Character and height ----------------------------------------------

    private void chooseCharacter(double x, double z, Shape p) {
        double a = noise.smooth(CHARACTER_A, 520, x, z, p.detail)
                  + 0.25 * noise.smooth(CHARACTER_A_DETAIL, 140, x, z, p.detail);
        double b = noise.smooth(CHARACTER_B, 610, x, z, p.detail)
                  + 0.25 * noise.smooth(CHARACTER_B_DETAIL, 150, x, z, p.detail);
        a = smoothstep(-0.22, 0.22, a);
        b = smoothstep(-0.22, 0.22, b);
        p.sheer   = a * b;
        p.ribbed  = a * (1 - b);
        p.stepped = (1 - a) * b;
        p.craggy  = (1 - a) * (1 - b);
    }

    /** Varies along the coast; craggy slopes are lower. */
    private double height(double x, double z, double strength, Shape p) {
        double along = noise.smooth(CLIFF_HEIGHT, 640, x, z, p.detail)
                      + 0.3 * noise.smooth(CLIFF_HEIGHT_DETAIL, 170, x, z, p.detail);
        double t = smoothstep(-0.75, 0.75, along);
        return (16 + 62 * Math.pow(t, 1.25)) * smoothstep(0, 0.75, strength) * (1 - 0.35 * p.craggy);
    }

    // ---- Outline -----------------------------------------------------------

    private void warp(double x, double z, Shape p) {
        p.warpedX = x + 10 * noise.smooth(WARP_X, 110, x, z, p.detail);
        p.warpedZ = z + 10 * noise.smooth(WARP_Z, 110, x, z, p.detail);
    }

    /** A sea cliff stands at the water, the other kind behind a beach. */
    private double behindFoot(double x, double z, double shore, Shape p) {
        double sea = smoothstep(-0.16, 0.16, land.at(NoiseLayer.CLIFF_TYPE, x, z));
        double beach = 100 + 45 * land.at(NoiseLayer.BEACH_WIDTH, x, z) + 12 * land.at(NoiseLayer.BEACH_EDGE, x, z);
        double line = (1 - sea) * beach + sea * 6;
        double outline = headlands(p) + buttresses(p) + ribs(p) - gullies(p);
        return shore - line + outline * (0.6 + 0.4 * sea) + 6 * sea;
    }

    /** Big blocks of the coast standing forward or back. */
    private double headlands(Shape p) {
        return (p.headland - 0.5) * 44;
    }

    private double buttresses(Shape p) {
        return (p.buttress - 0.5) * 22;
    }

    private double ribs(Shape p) {
        double crease = noise.crease(RIBS, 110, 1, p.warpedX, p.warpedZ, CREST, p.detail);
        return (5 + 13 * p.ribbed + 5 * p.craggy) * (crease - 0.62);
    }

    private double gullies(Shape p) {
        double crease = noise.crease(GULLIES, 150, 1, p.warpedX + 31, p.warpedZ - 57, CREST, p.detail);
        return (4 + 8 * p.ribbed + 6 * p.craggy + 3 * p.stepped) * (crease * crease - 0.1);
    }

    // ---- Profiles ----------------------------------------------------------

    /** The bank and what stands behind it, {@code u} metres behind the foot. */
    private void wall(double x, double z, double u, double height, Shape p) {
        double face = 0, depth = 0;
        if (p.sheer > 0) {
            face += p.sheer * bank(u, height, SHEER, p);
            depth += p.sheer * p.end;
        }
        if (p.ribbed > 0) {
            face += p.ribbed * bank(u, height, RIBBED, p);
            depth += p.ribbed * p.end;
        }
        if (p.stepped > 0) {
            face += p.stepped * steppedWall(x, z, u, height, p);
            depth += p.stepped * p.end;
        }
        if (p.craggy > 0) {
            face += p.craggy * bank(u, height, CRAGGY, p);
            depth += p.craggy * p.end;
        }
        double back = u - depth;

        p.face = face / height;
        p.rise = face;
        if (back < RELIEF_REACH) p.rise *= 1 + rimRelief(back, p);
        if (back < BARE_REACH) bareRim(x, z, u, back, p);
    }

    /**
     * An S-shaped rise of {@code height} metres that starts at {@code u = 0}: rounded at the foot, straight, rounded at
     * the rim. Lower banks are less steep, to have room for both rounds. Leaves where it ends in {@link Shape#end}.
     */
    private static double bank(double u, double height, Profile profile, Shape p) {
        double slope = Math.min(profile.slope, Math.sqrt(2 * height / (1 / profile.foot + 1 / profile.rim)));
        double foot = slope / profile.foot, rim = slope / profile.rim;
        // Points far apart need the rounds at least as long as the way between them
        double end = height / slope + (foot + rim) / 2;
        p.end = end;
        double least = p.detail.spacing > 1 ? p.detail.spacing / 2 : 0;
        if (foot < least || rim < least) {
            foot = Math.max(foot, least);
            rim = Math.max(rim, least);
            slope = Math.min(slope, 2 * height / (foot + rim));
            // Longer rounds start earlier, so that the middle of the bank stays where it was
            double earlier = (height / slope + (foot + rim) / 2 - end) / 2;
            u += earlier;
            p.end = end + earlier;
            end += 2 * earlier;
        }

        if (u <= 0) return 0;
        if (u >= end) return height;
        if (u < foot) return slope * u * u / (2 * foot);
        double left = end - u;
        if (left < rim) return height - slope * left * left / (2 * rim);
        return slope * (u - foot / 2);
    }

    /** Three banks with a gentle ledge after each of the lower two. */
    private double steppedWall(double x, double z, double u, double height, Shape p) {
        double ledge = ledgeWidth(x, z, p);
        double rise = bank(u, 0.40 * height, STEPPED, p);
        double from = p.end + ledge;
        rise += bank(u - from, 0.34 * height, STEPPED, p);
        from += p.end + ledge;
        rise += bank(u - from, 0.26 * height, STEPPED, p);
        p.end += from;
        return rise;
    }

    private double ledgeWidth(double x, double z, Shape p) {
        return 2 + 6 * smoothstep(-0.5, 0.6, noise.smooth(LEDGE_WIDTH, 120, x, z, p.detail));
    }

    // ---- Rim and face ------------------------------------------------------

    /** Share of the height by which the top stands higher or lower, block by block, fading behind the rim. */
    private double rimRelief(double back, Shape p) {
        double relief = (p.headland - 0.5) * 0.3 + (p.buttress - 0.5) * 0.14;
        return relief * smoothstep(RELIEF_REACH, 0, back) * p.detail.shown(48);
    }

    /** Rock shows on the face and the rim, and in patches a little further back. */
    private void bareRim(double x, double z, double u, double back, Shape p) {
        // Nothing in front of the foot, where no patch may be looked up either
        double foot = smoothstep(-1, 3, u);
        if (foot == 0) return;
        double edge = back + 5 * noise.smooth(RIM_EDGE, 17, x, z, p.detail)
                - BAYS * smoothstep(0.05, 0.55, noise.smooth(RIM_PATCHES, 43, x, z, p.detail));
        // The band where the rock ends is widened around its middle if points are too far apart for it
        double middle = 3 + 6 * p.craggy, half = 5 + 6 * p.craggy, spacing = p.detail.spacing;
        double rock = spacing > half
                ? smoothstep(middle + spacing, middle - spacing, edge)
                : smoothstep(middle + half, middle - half, edge);
        // Patches reach 0.9 at most, so they are only read where they could show
        if (rock < 0.9) {
            double patch = smoothstep(0.35, 0.6, noise.crease(RIM_PATCHES, 70, 2, x, z, 0, p.detail) - 0.25);
            rock = Math.max(rock, patch * smoothstep(BARE_REACH, 8, back) * 0.9);
        }
        p.rock = rock * foot;
    }
}
