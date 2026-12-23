package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * All the rock of mountains, which is to read as a few bold shapes from far away.
 *
 * <ul>
 * <li>Walls: the largest rocks set into a flank along the level of a bed, overlapping their neighbours, so that only
 *     their fronts and tops show. A wall runs some hundred metres, shrinking to its ends, and calm bare ground follows.
 * <li>Summits: a broad cluster half sunk into the top, which takes the place of the summit.
 * <li>Smaller rocks lie only where they would have fallen: in bounded groups at the foot of walls and in gullies, low on
 *     the mountain, the largest furthest out.
 * </ul>
 */
public final class MountainRule implements RockRule {

    /** Metres of height between the beds that walls stand on, and over which their levels drift. */
    private static final double BED = 100, DRIFT = 900;
    /** Degrees of slope from which a flank can carry a wall. */
    private static final double FLANK = 41;
    /** Metres over which walls and calm stretches take turns. */
    private static final double STRETCH = 260;
    /** Share of a rock's half height that its middle lies below its bed. */
    private static final double BELOW = 0.15;
    /** Metres around a summit that it is the highest of, and by how much. */
    private static final double AROUND = 36, PEAK_HIGH = 3;
    /** Metres of a step, and the most steps, in looking for the top. */
    private static final double STRIDE = 7;
    private static final int CLIMB = 8;
    /** Share of the summits that get a cluster. */
    private static final double PEAK_COVER = 0.7;
    /** Radians that a front strays from downhill. */
    private static final double ALONG_YAW = Math.toRadians(7);

    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] IN_WALL = {0, 0, 0, 1.5, 2, 4};
    private static final double[] ON_PEAK = {0, 0, 0, 1, 5, 0};
    private static final double[] FALLEN  = {2, 1.5, 0, 3, 0.3, 0};

    /** Metres above the sea from which fallen rock gets rarer, and above which there is none. */
    private static final double FEWER = 60, NONE = 170;
    /** Degrees of slope that fallen rock no longer rests on. */
    private static final double SLIDES = 40;
    /** Prominence per metre below which this is a gully. */
    private static final double GULLY = -0.09;
    /** Metres over which groups of fallen rock come and go. */
    private static final double GROUP = 65;
    /** Share of the spots at the best distance from the wall, in a group, that get a rock: large, medium, small. */
    private static final double LARGE = 0.16, MEDIUM = 0.16, SMALL = 0.12;

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        if (spot.mountain <= SteepRule.MOUNTAIN || spot.height < -5) return;
        if (spot.size == RockSize.values()[0]) {
            if (spot.slope < FLANK) crown(spot, out);
            else wall(spot, out);
        } else if (spot.size != RockSize.HUGE) {
            fallen(spot, out);
        }
    }

    private void wall(Spot spot, List<PlacedRock> out) {
        if (spot.slope < FLANK) return;
        double drift = BED * Hash.noise(spot.seed, 64, spot.x, spot.z, DRIFT);
        long bed = Math.round((spot.height - drift) / BED);
        double level = bed * BED + drift;
        double flat = Math.sqrt(spot.nx * spot.nx + spot.nz * spot.nz);
        // metres uphill to where the ground is at the bed's level; only the one spot of a cell next to it builds there
        double uphill = (level - spot.height) / (flat / spot.ny);
        if (Math.abs(uphill) > spot.size.spacing * spot.ny / 2) return;

        double stretch = smoothstep(0.48, 0.58,
                Hash.noise(spot.seed, 130 + (int) Math.floorMod(bed, 5L), spot.x, spot.z, STRETCH));
        if (spot.random(101) >= stretch) return;

        RockKind kind = Laying.pick(spot, IN_WALL, 104);
        double scale = (0.7 + 0.3 * stretch) * (0.85 + 0.25 * spot.random(103));
        double x = spot.x - spot.nx / flat * uphill, z = spot.z - spot.nz / flat * uphill;
        double[] turn = Laying.bedded(spot, ALONG_YAW, 0, 0, 102);
        Laying.build(spot, kind, turn, scale, x, level - BELOW * Laying.half(kind)[1] * scale, z, out);
    }

    /** Puts a broad cluster into a summit of the spot's cell, if the cell has one. */
    private void crown(Spot spot, List<PlacedRock> out) {
        double x = spot.x, z = spot.z, height = spot.height;
        // up to the nearest top
        for (int step = 0; step < CLIMB; step++) {
            double fromX = x, fromZ = z;
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                double toX = fromX + STRIDE * Math.cos(angle), toZ = fromZ + STRIDE * Math.sin(angle);
                double there = spot.ground.height(toX, toZ);
                if (there > height) {
                    x = toX;
                    z = toZ;
                    height = there;
                }
            }
            if (x == fromX && z == fromZ) break;
        }
        double cell = spot.size.spacing;
        // one spot to a summit: the one whose own cell it is in
        if (Math.floor(x / cell) != Math.floor(spot.x / cell) || Math.floor(z / cell) != Math.floor(spot.z / cell)) return;
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            if (height - spot.ground.height(x + AROUND * Math.cos(angle), z + AROUND * Math.sin(angle)) < PEAK_HIGH) {
                return;
            }
        }
        if (spot.random(101) >= PEAK_COVER) return;

        RockKind kind = Laying.pick(spot, ON_PEAK, 104);
        double scale = 0.75 + 0.3 * spot.random(103);
        double[] turn = Laying.bedded(spot, Math.PI, 0, 0, 102);
        // most of it below the top, which it replaces
        double middle = height - BELOW * Laying.half(kind)[1] * scale;
        double[] up = Laying.rotate(turn, 0, Laying.half(kind)[1] * scale, 0);
        out.add(new PlacedRock(kind, x - up[0], middle - up[1], z - up[2], turn, scale, Laying.soil(spot)));
    }

    private void fallen(Spot spot, List<PlacedRock> out) {
        double low = 1 - smoothstep(FEWER, NONE, spot.height);
        if (low == 0 || spot.slope > SLIDES) return;
        double group = smoothstep(0.6, 0.68, Hash.noise(spot.seed, 62, spot.x, spot.z, GROUP));
        if (group == 0) return;

        // 0 at the foot of the wall to 1 where the last stones lie
        double out1 = spot.footDistance() / Spot.FOOT_REACH;
        boolean gully = spot.prominence < GULLY * Math.min(Spot.FOOT_REACH, spot.size.metres);
        if (out1 > 1) {
            if (!gully) return;
            out1 = 0.5;
        }
        double share = switch (spot.size) {
            // the largest roll furthest
            case LARGE  -> LARGE * 4 * out1 * (1 - 0.7 * out1) * (1 - 0.5 * out1);
            case MEDIUM -> MEDIUM * (1 - out1);
            case SMALL  -> SMALL * (1 - out1) * (1 - out1);
            default     -> 0;
        };
        if (spot.random(111) >= share * group * low) return;

        double scale = 0.6 + 0.6 * spot.random(112);
        Laying.lay(spot, Laying.pick(spot, FALLEN, 113), Laying.fallen(spot, 0.5, 114), scale,
                0.3 + 0.15 * spot.random(117), out);
    }
}
