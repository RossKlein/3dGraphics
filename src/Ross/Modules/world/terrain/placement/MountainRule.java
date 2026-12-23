package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * All the rock of mountains. The ground there already reads as rock, so the placed rocks only add bold accents, in
 * three kinds of place, and most of a mountain stays bare. Every one of them has its lower edge in the ground, so that
 * no underside shows.
 *
 * <ul>
 * <li>Feet of walls: where a steep face rises from gentler ground, courses of rock stand in that ground and go up the
 *     face, for some hundred metres at a time, stepping down at the ends.
 * <li>Crags: in patches along the broken edges of the faces, rock leaning back into the slope, mostly inside it.
 * <li>Summits and sharp ridges: broad rocks deep in the crest, along its line.
 * </ul>
 *
 * <p>Smaller rocks lie only where they would have fallen: in bounded groups low on the mountain.
 */
public final class MountainRule implements RockRule {

    /*
     * Feet of walls. Degrees of slope: of the line that counts as the foot, and what must lie above and below it.
     */
    private static final double FOOT = 42, FACE_ABOVE = 48, GENTLE_BELOW = 36;
    /** Metres between the slopes that are looked at, how far to either side, and how far above and below the foot. */
    private static final double STEP = 6, SEARCH = 36, TELL = 18;
    /** Metres that a face rises over the first {@link #SEARCH} of them behind its foot, at least. */
    private static final double FACE_RISE = 34;
    /** Metres uphill of the foot that the second course stands. */
    private static final double SECOND = 28;
    /** Metres over which walled stretches and bare ones take turns. */
    private static final double STRETCH = 300;
    /** Degrees from level of the front of a rock in a wall. */
    private static final double WALL_FRONT = 82;

    /* Crags. */
    private static final double CRAG_SLOPE = 40;
    /** Metres that the ground stands above its surroundings on an edge or a rib. */
    private static final double EDGE = 2.5;
    /** Metres over which patches of crags come and go. */
    private static final double PATCH = 140;
    /** Degrees that a crag's front is steeper than the slope it leans in, and the steepest it gets. */
    private static final double STEEPER = 30, STEEPEST = 88;
    /** Metres that the middle of its front stands out of the ground at first. */
    private static final double OUT_LEAST = 8, OUT_MOST = 16;
    /** Share of the spots on an edge, in a patch, that get one: the largest class and huge. */
    private static final double CRAG_LARGEST = 0.7, CRAG_HUGE = 0.3;

    /* Summits and ridges. */
    private static final double AROUND = 36, PEAK_HIGH = 6, RIDGE_HIGH = 10, RIDGE_SLOPE = 45;
    /** Metres above the sea below which crests are grown over, and a rock on one would look set down there. */
    private static final double BARE_FROM = 180;
    /** Metres that a crest worth breaking stands above the ground {@link #AROUND} it. A gentler one is left round. */
    private static final double SHARP = 18;
    /** Metres of a step, and the most steps, in looking for the top. */
    private static final double STRIDE = 7;
    private static final int CLIMB = 8;
    private static final double PEAK_COVER = 0.8, RIDGE_LARGEST = 0.3, RIDGE_HUGE = 0.1;
    /** Share of a crest rock's height that is below the crest before it is seated. */
    private static final double CREST_HIDDEN = 0.6;

    /** Radians that a front strays from where it should face. */
    private static final double YAW = Math.toRadians(8);

    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] IN_WALL  = {0, 0, 0, 1.5, 2, 4};
    private static final double[] IN_CRAG  = {0, 0, 0, 2, 2, 3};
    private static final double[] ON_PEAK  = {0, 0, 2, 2, 3, 0};
    private static final double[] ON_RIDGE = {0, 0, 0, 2, 2, 1};
    private static final double[] FALLEN   = {2, 1.5, 0, 3, 0.3, 0};

    /* Fallen rock. */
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
        boolean largest = spot.size == RockSize.values()[0];
        if (!largest && spot.size != RockSize.HUGE) {
            fallen(spot, out);
        } else if (!summit(spot, out) && !foot(spot, largest, out)) {
            if (spot.prominence > RIDGE_HIGH && spot.slope < RIDGE_SLOPE && spot.height > BARE_FROM) ridge(spot, largest, out);
            else if (spot.prominence > EDGE && spot.slope > CRAG_SLOPE) crag(spot, largest, out);
        }
    }

    // ---------- feet of walls ----------

    /**
     * The largest rocks make the first course, huge ones the second and the low ends.
     *
     * @return whether a foot passes here, built on or not
     */
    private boolean foot(Spot spot, boolean largest, List<PlacedRock> out) {
        double flat = Math.sqrt(spot.nx * spot.nx + spot.nz * spot.nz);
        if (flat < 0.3) return false;
        double upX = -spot.nx / flat, upZ = -spot.nz / flat;
        double above = largest ? 0 : SECOND;
        // metres uphill to the foot, looked for where this spot's rock would stand on it
        double at = Double.NaN;
        for (double d = -SEARCH - above; d <= SEARCH - above; d += STEP) {
            if (slope(spot, spot.x + upX * d, spot.z + upZ * d) < FOOT
                    && slope(spot, spot.x + upX * (d + STEP), spot.z + upZ * (d + STEP)) >= FOOT) {
                at = d + STEP / 2;
                break;
            }
        }
        if (Double.isNaN(at)) return false;
        double footX = spot.x + upX * at, footZ = spot.z + upZ * at;
        if (slope(spot, footX + upX * TELL, footZ + upZ * TELL) < FACE_ABOVE
                || slope(spot, footX - upX * TELL, footZ - upZ * TELL) > GENTLE_BELOW
                // a face and not just a steep step
                || spot.ground.height(footX + upX * SEARCH, footZ + upZ * SEARCH)
                        - spot.ground.height(footX, footZ) < FACE_RISE) {
            return false;
        }

        double stretch = smoothstep(0.38, 0.54, Hash.noise(spot.seed, 130, footX, footZ, STRETCH));
        // one spot of the cells along the line builds there
        double away = at + above;
        if (Math.abs(away) > spot.size.spacing * spot.ny / 2 || stretch == 0) return true;
        // the second course only along the middle of a stretch; huge rocks on the line only make its ends
        double x = footX + upX * above, z = footZ + upZ * above;
        if (!largest && spot.random(101) >= (stretch > 0.9 ? 0.6 : 0)) return true;

        RockKind kind = Laying.pick(spot, IN_WALL, 104);
        double scale = (0.8 + 0.4 * stretch) * (0.85 + 0.25 * spot.random(103));
        double[] half = Laying.half(kind);
        double[] turn = leaning(spot, upX, upZ, Math.toRadians(WALL_FRONT), 102);
        // its front stands in the gentler ground, the rest goes into the face
        double in = 0.5 * half[2] * scale;
        x += upX * in;
        z += upZ * in;
        // on a spur there is no face for it to back into, and it would stand there by itself
        double back = 2 * half[2] * scale;
        if (spot.ground.height(x + upX * back, z + upZ * back) < spot.ground.height(footX, footZ) + half[1] * scale) {
            return true;
        }
        double middle = spot.ground.height(footX, footZ) + half[1] * scale;
        if (!largest) middle = spot.ground.height(x, z) + 0.6 * half[1] * scale;
        Laying.seat(spot, kind, turn, scale, x, middle, z, 0, -1, 0, false, out);
        return true;
    }

    /** Degrees of the slope over some twenty metres, the same whatever the size of rock. */
    private static double slope(Spot spot, double x, double z) {
        double side = 9;
        double dx = spot.ground.height(x + side, z) - spot.ground.height(x - side, z);
        double dz = spot.ground.height(x, z + side) - spot.ground.height(x, z - side);
        return Math.toDegrees(Math.atan(Math.hypot(dx, dz) / (2 * side)));
    }

    // ---------- crags ----------

    private void crag(Spot spot, boolean largest, List<PlacedRock> out) {
        double patch = smoothstep(0.46, 0.6, Hash.noise(spot.seed, 131, spot.x, spot.z, PATCH));
        if (spot.random(105) >= (largest ? CRAG_LARGEST : CRAG_HUGE) * patch) return;

        double flat = Math.sqrt(spot.nx * spot.nx + spot.nz * spot.nz);
        double upX = -spot.nx / flat, upZ = -spot.nz / flat;
        RockKind kind = Laying.pick(spot, IN_CRAG, 106);
        double scale = (largest ? 0.6 : 0.8) + 0.4 * spot.random(107);
        double front = Math.toRadians(Math.min(STEEPEST, spot.slope + STEEPER));
        double[] turn = leaning(spot, upX, upZ, front, 108);
        double[] ahead = Laying.rotate(turn, 0, 0, Laying.half(kind)[2] * scale);
        double stands = OUT_LEAST + (OUT_MOST - OUT_LEAST) * spot.random(109);
        Laying.seat(spot, kind, turn, scale,
                spot.x + spot.nx * stands - ahead[0],
                spot.height + spot.ny * stands - ahead[1],
                spot.z + spot.nz * stands - ahead[2],
                -spot.nx, -spot.ny, -spot.nz, false, out);
    }

    /** A turn with the front downhill, leaning back so that it rises at {@code front} radians from level. */
    private static double[] leaning(Spot spot, double upX, double upZ, double front, int n) {
        double heading = Math.atan2(-upX, -upZ) + YAW * (2 * spot.random(n) - 1);
        double back = 1 / Math.tan(front);
        return Laying.turn(heading, upX * back, upZ * back);
    }

    // ---------- summits and ridges ----------

    /** Puts a broad rock into the top of a summit in the spot's cell, if there is one. */
    private boolean summit(Spot spot, List<PlacedRock> out) {
        if (spot.prominence <= 0 || spot.height < BARE_FROM) return false;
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
        double drop = 0;
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            double below = height - spot.ground.height(x + AROUND * Math.cos(angle), z + AROUND * Math.sin(angle));
            if (below < PEAK_HIGH) return false;
            drop += below / 8;
        }
        if (drop < SHARP) return true;
        // one spot to a summit: one that is close to it
        if (Math.hypot(x - spot.x, z - spot.z) > 0.4 * spot.size.spacing) return false;
        if (spot.random(111) < PEAK_COVER) crest(spot, ON_PEAK, x, height, z, 0.7, out);
        return true;
    }

    private void ridge(Spot spot, boolean largest, List<PlacedRock> out) {
        if (!sharp(spot)) return;
        double patch = smoothstep(0.45, 0.6, Hash.noise(spot.seed, 132, spot.x, spot.z, PATCH));
        if (spot.random(112) >= (largest ? RIDGE_LARGEST : RIDGE_HUGE) * patch) return;
        crest(spot, ON_RIDGE, spot.x, spot.height, spot.z, 0.6, out);
    }

    /** Whether the ground falls away steeply from a ridge to both of its sides. */
    private static boolean sharp(Spot spot) {
        for (int i = 0; i < 4; i++) {
            double angle = i * Math.PI / 4, dx = AROUND * Math.cos(angle), dz = AROUND * Math.sin(angle);
            double one = spot.height - spot.ground.height(spot.x + dx, spot.z + dz);
            double other = spot.height - spot.ground.height(spot.x - dx, spot.z - dz);
            if (one > SHARP && other > SHARP) return true;
        }
        return false;
    }

    /** A rock with its long side along the crest at {@code x, height, z}, seated until neither side shows under it. */
    private static void crest(Spot spot, double[] weights, double x, double height, double z, double least,
                              List<PlacedRock> out) {
        int line = 0;
        double highest = -Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            double angle = i * Math.PI / 4, dx = AROUND * Math.cos(angle), dz = AROUND * Math.sin(angle);
            double both = spot.ground.height(x + dx, z + dz) + spot.ground.height(x - dx, z - dz);
            if (both > highest) {
                highest = both;
                line = i;
            }
        }
        RockKind kind = Laying.pick(spot, weights, 113);
        double scale = least + 0.4 * spot.random(114);
        // the front across the line of the crest
        double angle = line * Math.PI / 4;
        double heading = Math.atan2(-Math.sin(angle), Math.cos(angle)) + YAW * (2 * spot.random(115) - 1);
        double middle = height + (1 - 2 * CREST_HIDDEN) * Laying.half(kind)[1] * scale;
        Laying.seat(spot, kind, Laying.turn(heading, 0, 0), scale, x, middle, z, 0, -1, 0, true, out);
    }

    // ---------- fallen rock ----------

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
