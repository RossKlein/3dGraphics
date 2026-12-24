package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;

import java.util.List;

import static Ross.Modules.world.terrain.noise.Curves.smoothstep;

/**
 * All the rock of mountains.
 *
 * <ul>
 * <li>Steep faces: a skin of plates in courses, each turned to the plane of the ground under it. The shader bends them
 *     onto the ground and sinks them where it is gentle, so they are neither seated nor sunk here.
 * <li>Summits and sharp ridges: broad rocks deep in the crest, along its line.
 * </ul>
 *
 * <p>Smaller rocks lie only where they would have fallen: in bounded groups low on the mountain.
 */
public final class MountainRule implements RockRule {

    /*
     * Plates. Metres a side of a cell, each of which holds one column of them: along a face that is at an angle to the
     * grid they stand further apart than this.
     */
    private static final double COLUMN = 115;
    /** Metres of height between the courses, which is 93 m along a face of 57 degrees. */
    private static final double COURSE = 78;
    /** Degrees of slope around a cell's middle from which its plates are looked at, and over how far to either side. */
    private static final double CELL_SLOPE = 12, BROAD = 32;
    /** Degrees from which ground counts as steep, and the least share of the ground under a plate that must be. */
    private static final double STEEP = 40, LEAST_STEEP = 0.3;
    /** Degrees by which it is less high up, where gentler ground is bare as well, and the heights in between. */
    private static final double THINNER = 11, THIN_FROM = 140, THIN_ALL = 280;
    /** Metres to either side over which that slope is taken. */
    private static final double NEAR = 20;
    /** Points across and along a plate at which the ground is looked at. */
    private static final int ACROSS = 5, ALONG = 5;
    /**
     * Metres along a plate's normal that the ground under it may be from its plane: beyond, the shader does not reach
     * it, and two plates meet instead, one from each side.
     */
    private static final double OFF_PLANE = 66;
    /**
     * A plate lies flat on the ground where the cosine of the angle between them is at least this. Bent over more than
     * that the shader sinks it into the ground, so no more than a share of the points under it may be.
     */
    private static final double FLAT = 0.68, MOST_ASKEW = 0.5;
    private static final double SMALLEST_PLATE = 1.6, LARGEST_PLATE = 1.95;
    /** Shares of its size that each of the four quarters of a plate is tried at where the whole does not fit. */
    private static final double[] QUARTERS = {0.55, 0.38};
    /** The most metres that the middle of a quarter is from that of the whole. */
    private static final double QUARTER_OFF = 70;
    /**
     * Parts a side that a cell is looked at in for ground that its courses leave bare, the cosine of the angle between
     * it and the cell up to which they do not, and the scales tried there, as shares of the largest.
     */
    private static final int SIDES = 2;
    private static final double SAME_WAY = 0.75;
    private static final double[] SIDE_SIZES = {0.42, 0.3};
    /** Radians that the beds are tipped at the most, and the metres over which that changes. */
    private static final double BEDS_TIP = Math.toRadians(5), MASSIF = 3000;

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

    /** Metres over which patches of rock on ridges come and go. */
    private static final double PATCH = 140;
    /** Radians that a front strays from where it should face. */
    private static final double YAW = Math.toRadians(8);

    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] ON_PEAK  = {0, 0, 2, 2, 3, 0};
    private static final double[] ON_RIDGE = {0, 0, 0, 2, 2, 1};
    private static final double[] FALLEN   = {2, 1.5, 0, 3, 0, 0};
    /** For large blocks, of which a round one would look set down on the grass. */
    private static final double[] BROKEN_OFF = {0, 3, 0, 1};
    private static final double[] PLATES   = {0, 0, 0, 0, 0, 0, 1};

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
        } else if (!summit(spot, out)
                && spot.prominence > RIDGE_HIGH && spot.slope < RIDGE_SLOPE && spot.height > BARE_FROM) {
            ridge(spot, largest, out);
        }
    }

    // ---------- plates ----------

    @Override public boolean celled(RockSize size) { return size == RockSize.values()[0]; }

    @Override public double cellSpan(RockSize size) { return COLUMN; }

    /**
     * Lays the plates of the courses that cross the cell. Each cell holds one column of them, along whichever axis the
     * ground falls more, so that the columns of a face stand side by side.
     */
    @Override
    public void cell(Spot spot, long i, long j, List<PlacedRock> out) {
        double x = (i + 0.5) * COLUMN, z = (j + 0.5) * COLUMN;
        double gx = (spot.ground.height(x + BROAD, z) - spot.ground.height(x - BROAD, z)) / (2 * BROAD);
        double gz = (spot.ground.height(x, z + BROAD) - spot.ground.height(x, z - BROAD)) / (2 * BROAD);
        if (Math.hypot(gx, gz) < Math.tan(Math.toRadians(CELL_SLOPE))) {
            sides(spot, i, j, gx, gz, false, out);
            return;
        }
        boolean alongX = Math.abs(gx) >= Math.abs(gz);
        double rise = alongX ? gx : gz;
        double reach = Math.abs(rise) * COLUMN / 2;
        double height = spot.ground.height(x, z);
        boolean any = false;
        for (long course = (long) Math.ceil((height - reach) / COURSE); course * COURSE < height + reach; course++) {
            any = true;
            long hash = Hash.of(spot.seed, 140 + course, i, j);
            spot.key = Hash.mix(hash + 1);
            double along = (course * COURSE - height) / rise;
            // joints of one course lie between those of the next
            double across = ((course & 1) == 0 ? -0.25 : 0.25) * COLUMN;
            plate(spot, x + (alongX ? along : across), z + (alongX ? across : along), out);
        }
        sides(spot, i, j, gx, gz, any, out);
    }

    /**
     * Smaller plates for what the courses of a cell leave bare: steep ground that faces another way than the cell as a
     * whole, as on the far side of a crest, and all of it if no course crosses the cell.
     *
     * @param gx rise per metre of the cell as a whole, as is {@code gz}
     */
    private void sides(Spot spot, long i, long j, double gx, double gz, boolean courses, List<PlacedRock> out) {
        double part = COLUMN / SIDES;
        for (int n = 0; n < SIDES * SIDES; n++) {
            double x = i * COLUMN + (n % SIDES + 0.5) * part, z = j * COLUMN + (n / SIDES + 0.5) * part;
            if (!inside(spot, x, z)) continue;
            double sx = (spot.ground.height(x + NEAR, z) - spot.ground.height(x - NEAR, z)) / (2 * NEAR);
            double sz = (spot.ground.height(x, z + NEAR) - spot.ground.height(x, z - NEAR)) / (2 * NEAR);
            if (Math.hypot(sx, sz) < steepFrom(spot.ground.height(x, z))) continue;
            double agree = (1 + sx * gx + sz * gz) / Math.sqrt((1 + sx * sx + sz * sz) * (1 + gx * gx + gz * gz));
            if (courses && agree > SAME_WAY) continue;
            spot.key = Hash.of(spot.seed, 130 + n, i, j);
            spot.moveTo(x, z);
            if (spot.mountain <= SteepRule.MOUNTAIN) continue;
            for (double share : SIDE_SIZES) if (fit(spot, x, z, share * LARGEST_PLATE, out)) break;
        }
    }

    /** The rise per metre from which ground of a height counts as steep. */
    private static double steepFrom(double height) {
        return Math.tan(Math.toRadians(STEEP - THINNER * smoothstep(THIN_FROM, THIN_ALL, height)));
    }

    /**
     * One plate with its middle at {@code x, z}, or a smaller one for each of its quarters where the ground is too
     * rugged for a whole one, or only some of it steep, so that no part of a face is left bare.
     */
    private void plate(Spot spot, double x, double z, List<PlacedRock> out) {
        // the quarters of a plate outside the square may lie in it
        if (x < spot.minX - QUARTER_OFF || x >= spot.maxX + QUARTER_OFF
                || z < spot.minZ - QUARTER_OFF || z >= spot.maxZ + QUARTER_OFF) return;
        spot.moveTo(x, z);
        double scale = SMALLEST_PLATE + (LARGEST_PLATE - SMALLEST_PLATE) * spot.random(120);
        if (spot.mountain > SteepRule.MOUNTAIN && fit(spot, x, z, scale, out)) return;

        double gx = (spot.ground.height(x + BROAD, z) - spot.ground.height(x - BROAD, z)) / (2 * BROAD);
        double gz = (spot.ground.height(x, z + BROAD) - spot.ground.height(x, z - BROAD)) / (2 * BROAD);
        double rise = Math.max(1e-6, Math.hypot(gx, gz)), upX = gx / rise, upZ = gz / rise;
        double[] half = Laying.half(Laying.pick(spot, PLATES, 121));
        double wide = half[0] * scale / 2, deep = half[1] * scale / 2 / Math.sqrt(1 + rise * rise);
        long key = spot.key;
        for (int n = 0; n < 4; n++) {
            double u = (n & 1) == 0 ? -wide : wide, w = (n & 2) == 0 ? -deep : deep;
            double px = x - upZ * u + upX * w, pz = z + upX * u + upZ * w;
            if (!inside(spot, px, pz)) continue;
            spot.key = Hash.mix(key + 1 + n);
            spot.moveTo(px, pz);
            if (spot.mountain <= SteepRule.MOUNTAIN) continue;
            for (double share : QUARTERS) if (fit(spot, px, pz, share * scale, out)) break;
        }
        spot.key = key;
    }

    private static boolean inside(Spot spot, double x, double z) {
        return x >= spot.minX && x < spot.maxX && z >= spot.minZ && z < spot.maxZ;
    }

    /**
     * Lays a plate on the plane that comes nearest to the ground under all of it, if enough of that ground is steep.
     *
     * @return false if some of the ground is too far off the plane for a plate of this scale, or too little is steep
     */
    private boolean fit(Spot spot, double x, double z, double scale, List<PlacedRock> out) {
        RockKind kind = Laying.pick(spot, PLATES, 121);
        double[] half = Laying.half(kind);

        // uphill, first as the ground around the middle has it
        double gx = (spot.ground.height(x + BROAD, z) - spot.ground.height(x - BROAD, z)) / (2 * BROAD);
        double gz = (spot.ground.height(x, z + BROAD) - spot.ground.height(x, z - BROAD)) / (2 * BROAD);
        double rise = Math.hypot(gx, gz);
        if (rise < 0.1) return true;
        double upX = gx / rise, upZ = gz / rise;

        // the plate is shorter on the map than on the slope
        double wide = half[0] * scale, deep = half[1] * scale / Math.sqrt(1 + rise * rise);
        double[] heights = new double[ACROSS * ALONG], slopesX = new double[ACROSS * ALONG];
        double[] slopesZ = new double[ACROSS * ALONG];
        double middle = 0, across = 0, along = 0, acrossSquares = 0, alongSquares = 0;
        int steep = 0;
        for (int n = 0; n < heights.length; n++) {
            double u = wide * (2.0 * (n % ACROSS) / (ACROSS - 1) - 1), w = deep * (2.0 * (n / ACROSS) / (ALONG - 1) - 1);
            double px = x - upZ * u + upX * w, pz = z + upX * u + upZ * w;
            double h = spot.ground.height(px, pz);
            heights[n] = h;
            middle += h / heights.length;
            across += u * h;
            along += w * h;
            acrossSquares += u * u;
            alongSquares += w * w;
            double sx = spot.ground.height(px + NEAR, pz) - spot.ground.height(px - NEAR, pz);
            double sz = spot.ground.height(px, pz + NEAR) - spot.ground.height(px, pz - NEAR);
            slopesX[n] = sx / (2 * NEAR);
            slopesZ[n] = sz / (2 * NEAR);
            if (Math.hypot(sx, sz) > 2 * NEAR * steepFrom(h)) steep++;
        }
        if (steep < LEAST_STEEP * heights.length) return false;

        double sideways = across / acrossSquares, forward = along / alongSquares;
        gx = -upZ * sideways + upX * forward;
        gz = upX * sideways + upZ * forward;
        double fitted = Math.hypot(gx, gz);
        if (fitted < 0.1) return true;
        double normal = 1 / Math.sqrt(1 + fitted * fitted);
        int askew = 0;
        for (int n = 0; n < heights.length; n++) {
            double u = wide * (2.0 * (n % ACROSS) / (ACROSS - 1) - 1), w = deep * (2.0 * (n / ACROSS) / (ALONG - 1) - 1);
            double plane = middle + sideways * u + forward * w;
            // metres along the plate's normal to the ground, which is how the shader looks for it
            double nearing = normal * (1 + Math.max(0, gx * slopesX[n] + gz * slopesZ[n]));
            if (Math.abs(heights[n] - plane) > OFF_PLANE * nearing) return false;
            double agree = normal * (1 + gx * slopesX[n] + gz * slopesZ[n])
                    / Math.sqrt(1 + slopesX[n] * slopesX[n] + slopesZ[n] * slopesZ[n]);
            if (agree < FLAT && ++askew > MOST_ASKEW * heights.length) return false;
        }

        // the front downhill and leaning back by as much as the plane does, which leaves x level
        double[] turn = Laying.turn(Math.atan2(-gx, -gz), gx / (fitted * fitted), gz / (fitted * fitted));
        double tip = BEDS_TIP * (2 * Hash.noise(spot.seed, 141, x, z, MASSIF) - 1);
        // one outside the square is laid by its own
        if (inside(spot, x, z)) {
            out.add(new PlacedRock(kind, x, middle, z, Laying.rolled(turn, tip), scale, Laying.soil(spot)));
        }
        return true;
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
        // a large block on its own looks set down unless it is low, broad and mostly in the ground
        if (spot.size == RockSize.LARGE) {
            if (spot.random(115) < 0.5) return;
            Laying.layOvergrown(spot, Laying.pick(spot, BROKEN_OFF, 113), Laying.bedded(spot, 0.3, 0.7, 0, 114), scale,
                    0.66 + 0.12 * spot.random(117), out);
        } else {
            Laying.lay(spot, Laying.pick(spot, FALLEN, 113), Laying.fallen(spot, 0.5, 114), scale,
                    0.3 + 0.15 * spot.random(117), out);
        }
    }
}
