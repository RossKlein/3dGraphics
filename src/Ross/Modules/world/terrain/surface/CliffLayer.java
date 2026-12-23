package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.HashNoise;
import Ross.Modules.world.terrain.noise.NoiseLayer;
import Ross.Modules.world.terrain.noise.RockNoise;

import static Ross.Modules.world.terrain.noise.Curves.clamp;
import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/**
 * The coastal cliffs: where the cliff line runs, the shape of its face and rim, and the rock fallen from it.
 *
 * <p>A cliff is one of four characters or a blend of them: a sheer wall, a ribbed wall, a stepped wall or a craggy
 * slope. Distances in here are mostly metres behind the foot of the face, negative in front of it.
 */
public final class CliffLayer implements SurfaceLayer {

    /** Metres out to sea beyond which no cliff reaches. */
    static final double REACH_TO_SEA = 70;

    /** Lower cliffs than this are left out, and they are complete from the second height on. */
    private static final double LOWEST = 1.5, COMPLETE = 5;
    /** Metres behind the rim after which its relief has faded to a few centimetres. */
    private static final double RELIEF_REACH = 128;
    /** Metres behind the rim after which no bare rock shows. */
    private static final double BARE_REACH = 40;
    /** Metres in front of the foot that fallen rock lies out to. */
    private static final double FALL_REACH = 22;

    /** The cliff at one point, and the scratch space to work it out. Each thread needs its own. */
    static final class Shape {
        /** Metres the cliff raises the ground. */
        double rise;
        /** Metres that blocks, grain and fallen rock add on top, or take away. */
        double bump;
        /** 0 to 1: how bare the rock is. */
        double rock;
        /** 0 at the foot of the face to 1 at its top. */
        double face;
        /** In front of a cliff line. */
        boolean front;
        /** 0 to 1: how much a cliff that stands in the water replaces the sea floor. */
        double overWater;

        /** How much of each character this stretch has; together 1. */
        private double sheer, ribbed, stepped, craggy;
        /** The position bent out of shape, so that nothing runs straight. */
        private double warpedX, warpedZ;

        private final Cell headland = new Cell();
        private final Cell buttress = new Cell();
        private final Cell facet = new Cell();
        private final Cell block = new Cell();

        /** No cliff. */
        void clear() {
            rise = 0;
            bump = 0;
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
        shape(point.x, point.z, point.shore, strength, face);
        if (point.shore >= 0) {
            point.height += face.rise;
        } else {
            // A cliff may stand out into the water, and its foot is at sea level there
            point.height += (face.rise - point.height) * face.overWater;
        }
        point.height += face.bump;

        point.rock = face.rock;
        point.beforeCliff = face.front;
    }

    /**
     * @param shore    metres to the coastline, negative in water
     * @param strength how strongly a cliff stands here, above 0 and at most 1
     * @param p        cleared, then filled
     */
    void shape(double x, double z, double shore, double strength, Shape p) {
        p.clear();
        chooseCharacter(x, z, p);
        double height = height(x, z, strength, p);
        if (height <= LOWEST) return;

        warp(x, z, p);
        noise.cells(BUTTRESS_CELLS, 58, p.warpedX, p.warpedZ, p.buttress);
        noise.cells(FACET_CELLS, 19, p.warpedX, p.warpedZ, p.facet);

        double u = behindFoot(x, z, shore, p);
        p.front = u < 0;
        if (u > 0) wall(x, z, u, height, p);
        if (u <= 0.5 && u > -FALL_REACH) fallenRock(x, z, u, p);

        // Where a cliff runs out it fades, or its last metre and a half would be a step across open ground
        double presence = smoothstep(LOWEST, COMPLETE, height);
        p.rise *= presence;
        p.bump *= presence;
        p.rock *= presence;
        p.overWater = presence * Math.min(1, p.face / 0.05);
    }

    // ---- Character and height ----------------------------------------------

    private void chooseCharacter(double x, double z, Shape p) {
        double a = noise.smooth(CHARACTER_A, 520, x, z) + 0.25 * noise.smooth(CHARACTER_A_DETAIL, 140, x, z);
        double b = noise.smooth(CHARACTER_B, 610, x, z) + 0.25 * noise.smooth(CHARACTER_B_DETAIL, 150, x, z);
        a = smoothstep(-0.22, 0.22, a);
        b = smoothstep(-0.22, 0.22, b);
        p.sheer   = a * b;
        p.ribbed  = a * (1 - b);
        p.stepped = (1 - a) * b;
        p.craggy  = (1 - a) * (1 - b);
    }

    /** Varies along the coast; craggy slopes are lower. */
    private double height(double x, double z, double strength, Shape p) {
        double along = noise.smooth(CLIFF_HEIGHT, 640, x, z) + 0.3 * noise.smooth(CLIFF_HEIGHT_DETAIL, 170, x, z);
        double t = smoothstep(-0.75, 0.75, along);
        return (16 + 62 * Math.pow(t, 1.25)) * smoothstep(0, 0.75, strength) * (1 - 0.35 * p.craggy);
    }

    // ---- Outline -----------------------------------------------------------

    private void warp(double x, double z, Shape p) {
        p.warpedX = x + 14 * noise.smooth(WARP_X, 75, x, z) + 3.5 * noise.smooth(FINE_WARP_X, 19, x, z);
        p.warpedZ = z + 14 * noise.smooth(WARP_Z, 75, x, z) + 3.5 * noise.smooth(FINE_WARP_Z, 19, x, z);
    }

    /** A sea cliff stands at the water, the other kind behind a beach. */
    private double behindFoot(double x, double z, double shore, Shape p) {
        double sea = smoothstep(-0.12, 0.12, land.at(NoiseLayer.CLIFF_TYPE, x, z));
        double beach = 100 + 45 * land.at(NoiseLayer.BEACH_WIDTH, x, z) + 12 * land.at(NoiseLayer.BEACH_EDGE, x, z);
        double line = (1 - sea) * beach + sea * 6;
        double outline = headlands(p) + buttresses(p) + facets(sea, p) + joints(p) + ribs(p) - gullies(p);
        return shore - line + outline * (0.6 + 0.4 * sea) + 6 * sea;
    }

    /** Big blocks of the coast standing forward or back, meeting smoothly. */
    private double headlands(Shape p) {
        Cell c = p.headland;
        noise.cells(HEADLAND_CELLS, 150, p.warpedX + 400, p.warpedZ - 250, c);
        return (c.value - 0.5) * 44 * smoothstep(0, 14, c.edge);
    }

    private double buttresses(Shape p) {
        return (p.buttress.value - 0.5) * 24;
    }

    private double facets(double sea, Shape p) {
        return (p.facet.value - 0.5) * (4 + 3 * p.sheer * sea + 4 * p.craggy);
    }

    /** Cracks along the borders of buttresses and facets. */
    private double joints(Shape p) {
        double wide = (7 * p.sheer + 4 * p.stepped + 3 * p.ribbed) * (1 - Math.min(1, p.buttress.edge / 4.5));
        return -(wide + 2.2 * (1 - Math.min(1, p.facet.edge / 1.6)));
    }

    private double ribs(Shape p) {
        double crease = noise.crease(RIBS, 46, 3, p.warpedX, p.warpedZ);
        return (6 + 22 * p.ribbed + 7 * p.craggy) * (crease - 0.55);
    }

    private double gullies(Shape p) {
        double crease = noise.crease(GULLIES, 85, 2, p.warpedX + 31, p.warpedZ - 57);
        return (5 + 12 * p.ribbed + 9 * p.craggy + 4 * p.stepped) * Math.pow(crease, 3);
    }

    // ---- Profiles ----------------------------------------------------------

    /** The face and what stands on it and behind it, {@code u > 0} metres behind the foot. */
    private void wall(double x, double z, double u, double height, Shape p) {
        double ledge = p.stepped > 0 ? ledgeWidth(x, z, p) : 0;
        // Each profile starts at the foot with a hard corner
        p.face = p.sheer * sheerWall(u, height)
               + p.ribbed * ribbedWall(u, height)
               + p.stepped * steppedWall(u, ledge)
               + p.craggy * craggySlope(u, height);
        // How far behind the foot the face ends
        double depth = p.sheer * sheerDepth(height)
                     + p.ribbed * ribbedDepth(height)
                     + p.stepped * 2.2 * ledge
                     + p.craggy * slopeDepth(height);
        double back = u - depth;

        p.rise = height * p.face;
        if (back < RELIEF_REACH) p.rise *= 1 + rimRelief(back, p);
        if (p.craggy > 0.05 && back < 12) craggyBlocks(u, back, p);
        if (back < BARE_REACH) bareRim(x, z, back, p);
    }

    private static double sheerDepth(double height) { return 1.5 + 0.05 * height; }

    private static double ribbedDepth(double height) { return 3 + 0.22 * height; }

    private static double slopeDepth(double height) { return 0.72 * height; }

    private static double sheerWall(double u, double height) {
        return clamp(u / sheerDepth(height), 0, 1);
    }

    /** Steep below, then leaning back towards the top. */
    private static double ribbedWall(double u, double height) {
        return 0.35 * clamp(u / 1.5, 0, 1) + 0.65 * clamp(u / ribbedDepth(height), 0, 1);
    }

    /** Three walls with a ledge after each of the lower two. */
    private static double steppedWall(double u, double ledge) {
        return 0.40 * clamp(u / 1.8, 0, 1)
             + 0.34 * clamp((u - ledge) / 1.8, 0, 1)
             + 0.26 * clamp((u - 2.1 * ledge) / 1.8, 0, 1);
    }

    private double ledgeWidth(double x, double z, Shape p) {
        return 5 + 7 * smoothstep(-0.5, 0.6, noise.smooth(LEDGE_WIDTH, 120, x, z)) + 3 * (p.facet.value - 0.5);
    }

    /** A small step at the foot, then a slope that flattens out at the top. */
    private static double craggySlope(double u, double height) {
        double t = clamp(u / slopeDepth(height), 0, 1);
        return 0.16 * clamp(u / 1.2, 0, 1) + 0.84 * (1 - Math.pow(1 - t, 1.35));
    }

    // ---- Rim and face ------------------------------------------------------

    /** Share of the height that spikes add and notches cut, fading behind the rim. */
    private double rimRelief(double back, Shape p) {
        double spikes = noise.crease(SPIKES, 48, 3, p.warpedX - 83, p.warpedZ + 19);
        double notch = noise.crease(NOTCHES, 52, 2, p.warpedX + 140, p.warpedZ + 60);
        double relief = (p.headland.value - 0.5) * 0.34
                      + (p.buttress.value - 0.5) * 0.24
                      + (p.facet.value - 0.5) * (0.10 + 0.10 * p.craggy)
                      + (spikes - 0.6) * (0.14 + 0.42 * p.craggy + 0.18 * p.ribbed)
                      - 0.30 * Math.pow(notch, 4) * (1 - 0.5 * p.craggy);
        return Math.min(relief, 0.22) * Math.exp(-Math.max(0, back) / 16);
    }

    /** Blocks of rock standing out of a craggy face. */
    private void craggyBlocks(double u, double back, Shape p) {
        noise.cells(BLOCK_CELLS, 8.5, p.warpedX, p.warpedZ, p.block);
        double block = 4.2 * (p.block.value - 0.5) - 1.5 * (1 - Math.min(1, p.block.edge / 1.1));
        p.bump += p.craggy * smoothstep(0, 3, u) * smoothstep(12, 0, back) * block;
    }

    /** Rock shows on the face and the rim, and in patches a little further back. It is rough where it shows. */
    private void bareRim(double x, double z, double back, Shape p) {
        double edge = back + 5 * noise.smooth(RIM_EDGE, 17, x, z);
        double rock = smoothstep(9 + 12 * p.craggy, 2, edge);
        // Patches reach 0.9 at most, so they are only read where they could show
        if (rock < 0.9) {
            double patch = smoothstep(0.35, 0.6, noise.crease(RIM_PATCHES, 70, 2, x, z) - 0.25);
            rock = Math.max(rock, patch * smoothstep(BARE_REACH, 8, back) * 0.9);
        }
        p.rock = rock;
        if (rock > 0) p.bump += rock * 1.6 * (noise.crease(RIM_GRAIN, 11, 2, x, z) - 0.6);
    }

    // ---- Fallen rock -------------------------------------------------------

    /** Boulders and smaller stones at the foot, most of them close to the face. */
    private void fallenRock(double x, double z, double u, Shape p) {
        double density = 0.25 + 0.35 * p.craggy + 0.2 * p.ribbed
                + 0.25 * smoothstep(0, 0.6, noise.smooth(FALLEN_DENSITY, 90, x, z));
        density *= smoothstep(-FALL_REACH, -3, u);
        rocks(x, z, BOULDER_CELLS, BOULDER_SHAPE, 9.5, density, p);
        rocks(x, z, STONE_CELLS, STONE_SHAPE, 4.6, density * 1.3, p);
    }

    /** At most one rounded rock to a cell of {@code size} metres, in {@code share} of the cells. */
    private void rocks(double x, double z, int cells, int shape, double size, double share, Shape p) {
        Cell c = p.block;
        noise.nearestCell(cells, size, x, z, c);
        if (c.value >= share) return;
        double radius = size * (0.22 + 0.20 * fraction(c.value * 37));
        double d = c.nearest / radius;
        if (d >= 1) return;
        double height = radius * 0.95 * Math.min(1, (1 - d) * 2.2) * (0.8 + 0.4 * noise.smooth(shape, 4, x, z));
        p.bump = Math.max(p.bump, height);
        p.rock = 1;
    }
}
