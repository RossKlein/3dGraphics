package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockCatalog;
import Ross.Modules.rock.RockSize;

/**
 * A place where a rock of one size could lie, and the ground there as such a rock feels it: slopes are taken over about
 * its own width. One thread only.
 */
public final class Spot {

    /** How far off steep ground is looked for, in metres, and how steep it has to be: the rise per metre. */
    static final double FOOT_REACH = 36;

    /** The square being made: a rule laying by cells need not work out a rock whose middle is outside it. */
    double minX, minZ, maxX, maxZ;
    private static final double FOOT_SLOPE = 0.85;
    /** Metres between the distances at which it is looked for. */
    private static final double FOOT_STEP = 6;

    /** The size of rock that is being placed. */
    RockSize size;
    /** World position in metres; {@code height} is above sea level. */
    double x, z, height;
    /** Unit normal of the ground. */
    double nx, ny, nz;
    /** Metres to the coastline: positive on land, negative in water. */
    double shore;
    /** 0 to 1: how much of a coastal cliff's face or rim, and of a mountain, this is. */
    double coastCliff, mountain;
    /** 0 to 1: how much of a coastal cliff is one sheer wall, and how much of it goes up in steps. */
    double sheer, stepped;
    /** Metres that the ground here lies above its surroundings, positive on ridges and rims, negative at a foot. */
    double prominence;
    /** Soil colour as 0xRRGGBB, and whether it is loose sand or shingle. */
    int soil;
    boolean sandy;
    /** 0 to 1: how much of a beach of gravel, or of the sea floor before one, this is. */
    double shingle;
    /** 0 to 1: how damp the climate is. */
    double damp;
    /** Which of the world's stones the rock here is and how white, see {@code StoneMap}. */
    int stone;

    /** Metres to the edge of a stream or river, and of its bend, as {@link Ross.Modules.world.terrain.surface.SurfaceProbe} has them. */
    double water, turn, broad;
    /** 0 to 1: how much that water is the pool of a spring. */
    double welling;

    /** Degrees from level. */
    double slope;
    /** What the random numbers follow from. */
    long key;
    long seed;
    RockCatalog catalog;
    Ground ground;

    /**
     * Degrees of slope up to which small rocks lie on the ground, and the most that it may have over a few metres to
     * either side, so that none lies on a step in a steep bank.
     */
    private static final double SHALLOW = 24, SHALLOW_AROUND = 33, AROUND = 5;

    private double foot, brink;

    /** The {@code n}-th random number of this spot, from 0 to 1. Always the same for a world, place and size. */
    double random(int n) { return Hash.unit(Hash.mix(key + n * 0x9E3779B97F4A7C15L)); }

    /** Takes the ground at a new place. The key and size must be set. */
    void moveTo(double x, double z) {
        this.x = x;
        this.z = z;
        // narrower than the rock, or banks lower than a large rock is wide would not count as steep for it
        double step = Math.max(1.5, 0.18 * size.metres);
        double dx = (ground.height(x + step, z) - ground.height(x - step, z)) / (2 * step);
        double dz = (ground.height(x, z + step) - ground.height(x, z - step)) / (2 * step);
        double length = Math.sqrt(dx * dx + dz * dz + 1);
        nx = -dx / length;
        ny = 1 / length;
        nz = -dz / length;
        slope = Math.toDegrees(Math.acos(ny));
        height = ground.height(x, z);

        double around = Math.max(6, Math.min(FOOT_REACH, size.metres)), diagonal = around * Math.sqrt(0.5);
        double ring = ground.height(x + around, z) + ground.height(x - around, z)
                + ground.height(x, z + around) + ground.height(x, z - around)
                + ground.height(x + diagonal, z + diagonal) + ground.height(x - diagonal, z + diagonal)
                + ground.height(x + diagonal, z - diagonal) + ground.height(x - diagonal, z - diagonal);
        prominence = height - ring / 8;
        foot = -1;
        brink = -1;

        ground.probe.moveTo(x, z);
        shore = ground.probe.shore();
        coastCliff = ground.probe.coastCliff();
        mountain = ground.probe.mountain();
        sheer = ground.probe.sheer();
        stepped = ground.probe.stepped();
        soil = ground.probe.soil();
        sandy = ground.probe.sandy();
        shingle = ground.probe.shingle();
        damp = ground.probe.damp();
        stone = ground.probe.stone();
        water = ground.probe.water();
        turn = ground.probe.turn();
        broad = ground.probe.broad();
        welling = ground.probe.welling();
    }

    /** Whether the ground is gentle enough for small rocks to lie on it. */
    boolean shallow() {
        if (slope > SHALLOW) return false;
        double dx = ground.height(x + AROUND, z) - ground.height(x - AROUND, z);
        double dz = ground.height(x, z + AROUND) - ground.height(x, z - AROUND);
        return Math.hypot(dx, dz) <= 2 * AROUND * Math.tan(Math.toRadians(SHALLOW_AROUND));
    }

    /** Metres to the nearest steep ground that rises from here, or infinity if none is within {@link #FOOT_REACH}. */
    double footDistance() {
        if (foot < 0) foot = steepDistance(1);
        return foot;
    }

    /** Likewise to where the ground drops away steeply: how far behind a rim this is. */
    double brinkDistance() {
        if (brink < 0) brink = steepDistance(-1);
        return brink;
    }

    private double steepDistance(int rising) {
        double nearest = Double.POSITIVE_INFINITY;
        for (int direction = 0; direction < 8; direction++) {
            double angle = direction * Math.PI / 4, ux = Math.cos(angle), uz = Math.sin(angle);
            double last = height;
            for (double d = FOOT_STEP; d <= FOOT_REACH && d < nearest; d += FOOT_STEP) {
                double here = ground.height(x + ux * d, z + uz * d);
                if (rising * (here - last) > FOOT_SLOPE * FOOT_STEP) nearest = d - FOOT_STEP;
                last = here;
            }
        }
        return nearest;
    }

    /** The highest the ground gets within {@code distance} metres uphill of here, which must be at most 36. */
    double heightUphill(double distance) {
        double level = Math.sqrt(nx * nx + nz * nz);
        if (level < 1e-3) return height;
        double highest = height;
        for (int i = 1; i <= 4; i++) {
            double d = distance * i / 4;
            highest = Math.max(highest, ground.height(x - nx / level * d, z - nz / level * d));
        }
        return highest;
    }
}
