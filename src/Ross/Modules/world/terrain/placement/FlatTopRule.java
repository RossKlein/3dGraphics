package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

/**
 * Broad slabs let into coastal cliffs with their tops level: the hill runs out onto the top from behind, and the front
 * juts out of the slope. Most lie along the rim, which they end in a flat edge; some are shelves further down the face.
 */
public final class FlatTopRule implements RockRule {

    /** Metres a side of the cells, each of which has one slab at the most: about as far apart as a slab is wide. */
    private static final double CELL = 24;
    /** Share of a cell that its place is moved about by. */
    private static final double JITTER = 0.5;
    /** How much of a coastal cliff the ground must be, and the metres above the sea from which it has these. */
    private static final double COASTAL = 0.15, LOWEST = 5;

    /** Metres to either side over which downhill is taken, and the least rise per metre for a cell to be on a bank. */
    private static final double BROAD = 9, BANK = 0.35;
    /** A rim has at least the first rise per metre below it and at most the second behind it, both over so many metres. */
    private static final double DROPS = 0.8, LEVELS = 0.55, OVER = 9;
    /** Metres down and up the bank within which its rim is looked for, and between the looks. */
    private static final double DOWN = 6, UP = 14, STEP = 2;

    /** Share of the cells with a rim that have a slab in it. */
    private static final double ON_RIM = 0.85;
    /** Rise per metre from which a face has shelves, and the share of the cells there that have one, by formation. */
    private static final double FACE = 1;
    private static final double IN_LEDGES = 0.5, ELSEWHERE = 0.15;

    /** Scales of the copies. They are of the large rocks, as the huge ones have no slabs. */
    private static final double SMALLEST = 1.5, LARGEST = 2.2;
    /** Half depths that the middle of a slab is out from the rim, and behind it at which its top is level with the hill. */
    private static final double OUT = 0.15, FLUSH = 0.35;
    /** Half depths into a face at which the top of a shelf runs into it, counted from its middle outwards. */
    private static final double SHELF = 0.2;
    /** Metres that a top stands above the ground it is level with, so that it shows. */
    private static final double SHOWN = 0.35;
    /** Share of a slab's height that has to be in the ground under its middle. */
    private static final double HELD = 0.3;
    /** Radians that a front strays from downhill, and the most rise per metre that a top is off level. */
    private static final double YAW = Math.toRadians(12), OFF_LEVEL = 0.05;

    private static final double[] SLABS = {0, 1};

    @Override public void place(Spot spot, List<PlacedRock> out) { }

    @Override public boolean celled(RockSize size) { return size == RockSize.LARGE; }

    @Override public double cellSpan(RockSize size) { return CELL; }

    @Override
    public void cell(Spot spot, long i, long j, List<PlacedRock> out) {
        spot.key = Hash.of(spot.seed, 160, i, j);
        double x = (i + 0.5 + JITTER * (spot.random(1) - 0.5)) * CELL;
        double z = (j + 0.5 + JITTER * (spot.random(2) - 0.5)) * CELL;
        spot.moveTo(x, z);
        if (spot.height < LOWEST) return;
        boolean crag = Crag.at(spot);
        if (!crag && (spot.coastCliff <= COASTAL || spot.mountain > SteepRule.MOUNTAIN)) return;

        Ground ground = spot.ground;
        double gx = (ground.height(x + BROAD, z) - ground.height(x - BROAD, z)) / (2 * BROAD);
        double gz = (ground.height(x, z + BROAD) - ground.height(x, z - BROAD)) / (2 * BROAD);
        double rise = Math.hypot(gx, gz);
        // a mountain has gentle ground too, where a slab would lie on the grass by itself
        if (rise < (crag ? FACE : BANK)) return;
        double upX = gx / rise, upZ = gz / rise;

        RockKind kind = Laying.pick(spot, SLABS, 3);
        double scale = SMALLEST + (LARGEST - SMALLEST) * spot.random(4);
        double deep = Laying.half(kind)[2] * scale;

        double rim = rim(ground, x, z, upX, upZ), middle, top;
        if (!Double.isNaN(rim)) {
            if (spot.random(5) >= ON_RIM) return;
            middle = rim - OUT * deep;
            top = ground.height(x + upX * (rim + FLUSH * deep), z + upZ * (rim + FLUSH * deep));
        } else {
            double share = Formation.at(spot) == Formation.LEDGES ? IN_LEDGES : ELSEWHERE;
            if (rise < FACE || spot.random(5) >= share) return;
            middle = 0;
            top = ground.height(x - upX * SHELF * deep, z - upZ * SHELF * deep);
        }
        lay(spot, kind, scale, x + upX * middle, top + SHOWN, z + upZ * middle, upX, upZ, out);
    }

    /** Metres up the bank from a place to where it levels off, or NaN if that is not near. */
    private static double rim(Ground ground, double x, double z, double upX, double upZ) {
        for (double d = -DOWN; d <= UP; d += STEP) {
            double here = ground.height(x + upX * d, z + upZ * d);
            double below = ground.height(x + upX * (d - OVER), z + upZ * (d - OVER));
            double behind = ground.height(x + upX * (d + OVER), z + upZ * (d + OVER));
            if (here - below > DROPS * OVER && behind - here < LEVELS * OVER) return d;
        }
        return Double.NaN;
    }

    /** Adds a slab with the middle of its flat top at {@code x, top, z}, unless the ground there does not hold it. */
    private static void lay(Spot spot, RockKind kind, double scale, double x, double top, double z, double upX, double upZ,
                            List<PlacedRock> out) {
        double height = kind.top()[3] * scale;
        spot.moveTo(x, z);
        if (spot.height < top - (1 - HELD) * height) return;

        double heading = Math.atan2(-upX, -upZ) + YAW * (2 * spot.random(6) - 1);
        double[] turn = Laying.level(kind, heading, OFF_LEVEL * (2 * spot.random(7) - 1),
                OFF_LEVEL * (2 * spot.random(8) - 1));
        double[] up = Laying.rotate(turn, 0, height, 0);
        out.add(new PlacedRock(kind, x - up[0], top - up[1], z - up[2], turn, scale, Laying.soil(spot)));
    }
}
