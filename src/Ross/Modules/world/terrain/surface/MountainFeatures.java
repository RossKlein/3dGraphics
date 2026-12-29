package Ross.Modules.world.terrain.surface;

import Ross.Modules.world.terrain.noise.RockNoise;
import Ross.Modules.world.terrain.region.LandRules;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;
import static Ross.Modules.world.terrain.noise.RockNoise.*;

/**
 * What gives the faces of mountains character, cut into them after their shape is known: shelves that are nearly level,
 * ledges that climb across a face, clefts that run down it, and perches, which are small flat tops standing out of a
 * face over a sheer drop. Each has noise of its own that says where there is any of it, so that one side of a mountain
 * is not like the next.
 *
 * <p>All of them leave the average height as it is, or nearly, so mountains keep their size.
 */
final class MountainFeatures {

    /** How much of a mountain a place is, 0 to 1, shore apart. */
    interface Amount {
        double at(SurfacePoint point, double x, double z);
    }

    /** One perch, kept as neighbouring points share it. */
    static final class Perch {
        private long column = Long.MIN_VALUE, row;
        private boolean there;
        private double x, z, top, radius;
    }

    /** Metres above the foot of a mountain from which there is any of this, and all of it: lower down are grassy hills. */
    private static final double LOWEST = 45, ALL = 130;

    /* Ledges. Metres of height from one to the next, and the share of that over which a face all but levels off. */
    private static final double SHELVES_APART = 62, SHELF = 0.34;
    private static final double RAMPS_APART = 96, RAMP = 0.2;
    /** By how much a face levels off on them. In between it is as much steeper as makes up for that. */
    private static final double LEVELLED = 0.95;
    /** Metres of height by which shelves stray from level, and the metres over which they do: these stay nearly level. */
    private static final double SHELF_STRAY = 16, SHELF_STRAY_OVER = 340;
    /** The same for the climbing ones, whose lines come out at 20 to 40 degrees. */
    private static final double RAMP_STRAY = 150, RAMP_STRAY_OVER = 520;
    /** Metres over which each comes and goes. */
    private static final double SHELF_RUN = 230, RAMP_RUN = 310;
    /**
     * Metres of height over which the edges of a ledge are rounded, how much more for every metre between the points of
     * the ground, and about how wide a ledge is on the map.
     */
    private static final double EDGE = 2.5, COARSER = 5, WIDTH = 20;
    /** The most of the bare rock that soil covers on a ledge, and the metres over which it does so more or less. */
    private static final double SOIL = 0.9, SOIL_OVER = 45;

    /* Clefts. */
    /** Metres that they are deep and across, between one and the next, and over which they come and go. */
    private static final double CLEFT_DEPTH = 9, CLEFT_WIDTH = 24, CLEFTS_APART = 150, CLEFT_RUN = 280;
    /** About how much the noise of their lines changes per metre where it is 0. */
    private static final double CLEFT_SLOPE = 2.6 / CLEFTS_APART;

    /* Perches. */
    /** Metres a side of the cells, each of which has one at the most, and metres from its middle that one can reach. */
    private static final double CELL = 150, REACH = 44;
    private static final double SMALLEST = 7, LARGEST = 12;
    /** Rise per metre of the faces that have any, at the least and the most, and of the drop below one. */
    private static final double GENTLEST = 0.95, STEEPEST = 2, DROP = 3;
    /** Share of the cells that have one where there are most of them, and the metres over which that changes. */
    private static final double SHARE = 0.8, PERCH_RUN = 700;
    /** Share by which the outline of one is uneven, and over how many metres. */
    private static final double RAGGED = 0.3, RAGGED_OVER = 28;

    private final RockNoise noise;
    private final Amount amounts;

    MountainFeatures(RockNoise noise, Amount amounts) {
        this.noise = noise;
        this.amounts = amounts;
    }

    /**
     * Cuts everything into the ground at a point, whose facets must be at it.
     *
     * @param amount how much of a mountain it is
     * @param height metres of it that are the mountain's
     * @return 0 to 1: how much of the bare rock is covered with soil because of it
     */
    double apply(SurfacePoint point, double amount, double height) {
        double shown = point.detail.shown(WIDTH) * smoothstep(0.1, 0.5, amount) * smoothstep(LOWEST, ALL, height);
        if (shown == 0) return 0;
        double flat = perch(point, amount, height, shown);
        // where there is a perch it is left whole
        double rest = shown * (1 - flat);
        point.height -= rest * cleft(point);
        flat = Math.max(flat, ledges(point, rest, SHELVES, SHELF_RUN, SHELVES_APART, SHELF, SHELVES_STRAY,
                SHELF_STRAY, SHELF_STRAY_OVER));
        flat = Math.max(flat, ledges(point, rest, RAMPS, RAMP_RUN, RAMPS_APART, RAMP, RAMPS_STRAY,
                RAMP_STRAY, RAMP_STRAY_OVER));
        if (flat == 0) return 0;
        return SOIL * flat * smoothstep(-0.3, 0.2, noise.smooth(SHELF_SOILS, SOIL_OVER, point.x, point.z, point.detail));
    }

    // ---- Ledges -----------------------------------------------------------

    /**
     * Raises or lowers the ground so that it has ledges along lines of about equal height, less what noise adds to it.
     *
     * @return 0 to 1: how much of a ledge the point is on
     */
    private double ledges(SurfacePoint point, double shown, int runs, double over, double apart, double share,
                          int strays, double stray, double strayOver) {
        double x = point.x, z = point.z;
        // sampled with the height as well, so that the ledges above one another do not all end together
        double run = shown * smoothstep(-0.15, 0.25, noise.smooth(runs, over, x + 1.3 * point.height, z, point.detail));
        if (run == 0) return 0;
        double up = (point.height - stray * noise.smooth(strays, strayOver, x, z, point.detail)) / apart;
        double sum = 0, edge = EDGE + COARSER * point.detail.spacing;
        for (int i = 0; i < 4; i++) sum += step(up + edge / apart * (i - 1.5) / 3, share);
        point.height += run * apart * share * LEVELLED / 2 * sum / 4;
        // soil gathers at the back and does not reach the lip
        double part = up - Math.floor(up);
        // and its border is as wide as the points are apart, or it would come out as teeth
        double border = Math.max(0.12 * share, point.detail.spacing / apart);
        return run * smoothstep(0, 0.35 * share, part) * smoothstep(share + border, share - border, part);
    }

    /** From 1 at the lip of a ledge down to -1 where the face rises from it, and slowly back up to the next lip. */
    private static double step(double up, double share) {
        double part = up - Math.floor(up);
        return part < share ? 1 - 2 * part / share : -1 + 2 * (part - share) / (1 - share);
    }

    // ---- Clefts -----------------------------------------------------------

    /** Metres that a cleft is cut in here: along the lines where a noise is 0, which cross the faces at any angle. */
    private double cleft(SurfacePoint point) {
        double run = smoothstep(0.05, 0.4, noise.smooth(CLEFTS, CLEFT_RUN, point.x, point.z, point.detail));
        if (run == 0) return 0;
        double off = Math.abs(noise.smooth(CLEFT_LINES, CLEFTS_APART, point.x, point.z, point.detail)) / CLEFT_SLOPE;
        double in = Math.max(0, 1 - off / (CLEFT_WIDTH / 2));
        return run * CLEFT_DEPTH * in * (2 - in) * 0.9;
    }

    // ---- Perches ----------------------------------------------------------

    /** Raises the ground to the perch of the cell, if it has one. Returns 0 to 1: how much of its top this is. */
    private double perch(SurfacePoint point, double amount, double height, double shown) {
        long column = (long) Math.floor(point.x / CELL), row = (long) Math.floor(point.z / CELL);
        Perch perch = point.perch;
        if (perch.column != column || perch.row != row) find(point, perch, column, row);
        if (!perch.there) return 0;
        double off = Math.hypot(point.x - perch.x, point.z - perch.z);
        if (off >= REACH) return 0;
        double radius = perch.radius
                * (1 + RAGGED * noise.smooth(PERCH_EDGE, RAGGED_OVER, point.x, point.z, point.detail));
        double share = smoothstep(LandRules.MOUNTAIN_FROM, LandRules.MOUNTAIN_FULL, point.shore);
        double top = share * perch.top - DROP * Math.max(0, off - radius);
        double raised = Math.max(0, top - height) * smoothstep(REACH, 0.8 * REACH, off);
        point.height += shown * raised;
        return shown * smoothstep(radius + 1, radius - 3, off);
    }

    /** Works out the perch of a cell. It stays far enough inside to reach no other. */
    private void find(SurfacePoint point, Perch perch, long column, long row) {
        perch.column = column;
        perch.row = row;
        double room = CELL - 2 * REACH;
        perch.x = column * CELL + REACH + room * noise.chance(PERCH_X, column, row);
        perch.z = row * CELL + REACH + room * noise.chance(PERCH_Z, column, row);
        double many = smoothstep(-0.2, 0.3, noise.smooth(PERCHES, PERCH_RUN, perch.x, perch.z, point.detail));
        perch.there = noise.chance(PERCHES, column, row) < SHARE * many;
        if (!perch.there) return;
        double amount = amounts.at(point, perch.x, perch.z);
        point.facets.moveTo(perch.x, perch.z);
        double steepness = amount * point.facets.steepness;
        perch.there = amount > 0.4 && steepness > GENTLEST && steepness < STEEPEST;
        perch.top = amount * point.facets.height;
        perch.radius = SMALLEST + (LARGEST - SMALLEST) * noise.chance(PERCH_SIZE, column, row);
    }
}