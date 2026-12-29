package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

/**
 * How the rocks of one stretch of a sea cliff are arranged. A cliff is cut into stretches, each of one formation, and all
 * rocks of it face the same way: the way the cliff faces as a whole, not the ground under each.
 *
 * <p>Which formation a spot is in follows from its position alone, so squares can still be made in any order.
 */
enum Formation {

    /** Broad flat rocks in courses, one standing on the other. */
    LEDGES(new double[] {0, 1.5, 0, 0.5, 1, 6}, 0.85, 0.3, 0.9, 1.4, 0.8, 1.2, 8, 0),
    /** Few very large rocks side by side, with little between them. */
    BOULDERS(new double[] {4, 0, 0.5, 1, 4, 1}, 0.75, 0.15, 1.2, 1.7, 0.9, 1.4, 20, 0),
    /** A heavy upper course that leans out over a wall set back under it. */
    OVERHANG(new double[] {0.5, 1, 0, 1, 2, 5}, 1, 0.3, 1.2, 1.6, 1.2, 1.5, 8, 0.2),
    /** One upright wall: broad faces side by side, their tops in courses. Of cliffs whose ground is sheer. */
    WALL(new double[] {0, 0, 1, 0.2, 0, 7}, 1, 0.35, 1.1, 1.4, 1, 1, 5, 0),
    /** Lower walls, each up to the edge of the tread behind it. Of cliffs whose ground goes up in steps. */
    STEPS(new double[] {0, 1.5, 0, 1, 0, 5}, 1, 0.45, 0.6, 0.85, 1, 1, 7, 0);

    /** How much of a cliff has to be sheer or stepped for the formation of that. The other three go by chance. */
    static final double OF_ITS_OWN = 0.5;
    private static final int BY_CHANCE = 3;
    /** Metres from one course of a wall to the next, and those that a top is out of line at the most, up or down. */
    private static final double COURSE = 22, UNEVEN = 1.8;
    /** Metres that the top of a rock of the steps is below the edge of the tread at the most. */
    private static final double BELOW_TREAD = 2.5;

    /** Metres between the middles of the stretches, about. */
    private static final double STRETCH = 120;
    /** Metres to either side over which the way a cliff faces is taken. */
    private static final double BROAD = 28;
    /** Metres below the rim down to which a rock is of the upper course of an overhang. */
    private static final double UPPER = 16;
    /** Of the rocks under an overhang: the share of the usual cover, and of the usual size. */
    private static final double UNDER_COVER = 0.8, UNDER_SCALE = 0.75;

    /** Cosine of the lean up to which the top of a rock is brought level: more, and the whole rock would lie askew. */
    private static final double NEARLY_LEVEL = 0.88;

    /** Boulder, slab, tall, broken, cluster, face. */
    private final double[] weights;
    /** Share of the spots that get a rock. */
    private final double huge, large;
    private final double smallest, largest;
    /** How far the top of a rock is above its spot, in half heights. */
    private final double raisedLeast, raisedMost;
    /** Radians that a front strays from where the cliff faces. */
    private final double yaw;
    /** How far the upper course leans out, as a rise per metre; 0 if there is none. */
    private final double lean;

    Formation(double[] weights, double huge, double large, double smallest, double largest, double raisedLeast,
              double raisedMost, double yaw, double lean) {
        this.weights     = weights;
        this.huge        = huge;
        this.large       = large;
        this.smallest    = smallest;
        this.largest     = largest;
        this.raisedLeast = raisedLeast;
        this.raisedMost  = raisedMost;
        this.yaw         = Math.toRadians(yaw);
        this.lean        = lean;
    }

    /** The formation of the stretch that a spot is in: that of the nearest of the points strewn over the world, or of its ground. */
    static Formation at(Spot spot) {
        if (spot.sheer > OF_ITS_OWN) return WALL;
        if (spot.stepped > OF_ITS_OWN) return STEPS;
        long i = (long) Math.floor(spot.x / STRETCH), j = (long) Math.floor(spot.z / STRETCH);
        double nearest = Double.MAX_VALUE;
        long stretch = 0;
        for (long b = j - 1; b <= j + 1; b++) {
            for (long a = i - 1; a <= i + 1; a++) {
                long hash = Hash.of(spot.seed, 150, a, b);
                double x = (a + Hash.unit(Hash.mix(hash + 1))) * STRETCH, z = (b + Hash.unit(Hash.mix(hash + 2))) * STRETCH;
                double distance = Math.hypot(spot.x - x, spot.z - z);
                if (distance < nearest) {
                    nearest = distance;
                    stretch = hash;
                }
            }
        }
        return values()[(int) (Hash.unit(stretch) * BY_CHANCE)];
    }

    private static boolean single(RockKind kind) {
        return switch (kind.form()) {
            case BOULDER, SLAB, TALL, BROKEN -> true;
            case CLUSTER, FACE, PLATE        -> false;
        };
    }

    /**
     * Stands a huge or large rock in the cliff at the spot, or leaves the spot empty.
     *
     * @param steep 0 to 1: how much of a cliff the slope there makes it
     */
    void place(Spot spot, double steep, List<PlacedRock> out) {
        boolean under = lean > 0 && spot.heightUphill(Spot.FOOT_REACH) - spot.height > UPPER;
        double cover = (spot.size == RockSize.HUGE ? huge : large) * (under ? UNDER_COVER : 1);
        if (spot.random(1) >= cover * steep * steep) return;

        RockKind kind = Laying.pick(spot, weights, 2);
        double scale = (smallest + (largest - smallest) * spot.random(5)) * (under ? UNDER_SCALE : 1);
        double gx = spot.ground.height(spot.x + BROAD, spot.z) - spot.ground.height(spot.x - BROAD, spot.z);
        double gz = spot.ground.height(spot.x, spot.z + BROAD) - spot.ground.height(spot.x, spot.z - BROAD);
        double rise = Math.max(1e-6, Math.hypot(gx, gz)), tip = under ? 0 : lean;
        double heading = Math.atan2(-gx, -gz) + yaw * (2 * spot.random(7) - 1);
        double[] turn = single(kind) && kind.top()[1] > NEARLY_LEVEL
                ? Laying.level(kind, heading, -gx / rise * tip, -gz / rise * tip)
                : Laying.turn(heading, -gx / rise * tip, -gz / rise * tip);
        double high = Laying.half(kind)[1] * scale;
        double raised = switch (this) {
            case WALL  -> (Math.ceil((spot.height + 0.4 * high) / COURSE) * COURSE + UNEVEN * (2 * spot.random(4) - 1) - spot.height) / high;
            case STEPS -> (spot.heightUphill(Math.min(Spot.FOOT_REACH, 14)) - BELOW_TREAD * spot.random(4) - spot.height) / high;
            default    -> raisedLeast + (raisedMost - raisedLeast) * spot.random(4);
        };
        Laying.stand(spot, kind, turn, scale, raised, out);
    }
}
