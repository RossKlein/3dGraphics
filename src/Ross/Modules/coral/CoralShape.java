package Ross.Modules.coral;

import Ross.Modules.rock.SolidMesher;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The solid of one coral, in units of half its width: x and z from -1 to 1 or nearly, y up from the ground at 0, below
 * which there is a little more of it to stand in. It is a number of simple parts run into each other. Never changed once
 * made, so any thread may ask it.
 */
public final class CoralShape implements SolidMesher.Solid {

    /** How far below 0 it goes. */
    private static final double FOOT = -.16;

    /** A simple solid. */
    private interface Part {
        /** How far outside it a point is, less than 0 inside. */
        double outside(double x, double y, double z);
        /** 0 where it began to grow to 1 at its tips and rims. */
        double tip(double x, double y, double z);
        /** Its middle, and how far any of it is from there. */
        double[] sphere();
    }

    private final List<Part> parts = new ArrayList<>();
    private final double[][] spheres;
    private final double[]   box = {0, FOOT, 0, 0, 0, 0};
    private final int        seed;
    /** Over what length two parts run into each other; how high the lumps on them are, and how large. */
    private double merge, lumps, lumpSize = 1;
    /** Of rock that corals have grown: how high the knobs are that it is covered in, and from one to the next. */
    private double knobs, knobSize = 1;
    /** What is hollowed out of it. */
    private final List<Part> hollows = new ArrayList<>();

    CoralShape(CoralKind kind) {
        seed = kind.seed();
        if (kind.size().rock()) {
            // knobs of 2 m or so on the largest and of 1 m on the others
            merge    = .12;
            lumps    = .10;
            lumpSize = .40;
            knobSize = kind.size() == CoralSize.REEF ? .13 : .17;
            knobs    = .42 * knobSize;
        }
        SplittableRandom random = new SplittableRandom(seed * 0x9E3779B97F4A7C15L);
        switch (kind.form()) {
            case BOULDER  -> boulder(random);
            case LEDGES   -> ledges(random);
            case RIDGE    -> ridge(random);
            case FLAT     -> flat(random);
            case TOWER    -> tower(random);
            case STAGHORN -> staghorn(random, kind.size() == CoralSize.SMALL);
            case TABLE    -> table(random);
            case BRAIN    -> brain(random);
            case PILLAR   -> pillar(random);
            case LETTUCE  -> lettuce(random);
            case FAN      -> fan(random);
            case TUBES    -> tubes(random);
        }
        spheres = new double[parts.size()][];
        for (int i = 0; i < spheres.length; i++) {
            double[] s = spheres[i] = parts.get(i).sphere();
            for (int d = 0; d < 3; d++) {
                double reach = s[3] + lumps + knobs + .03;
                box[d + 3] = Math.max(box[d + 3], s[d] + reach);
                if (d != 1) box[d] = Math.min(box[d], s[d] - reach);
            }
        }
        // the spheres are wider than what is in them
        box[4] = top();
    }

    /** The least x, y and z of it, then the largest. */
    public double[] box() { return box; }

    /** How high it is. */
    public double height() { return box[4]; }

    private double top() {
        double top = 0;
        for (double x = -1; x <= 1; x += .08) {
            for (double z = -1; z <= 1; z += .08) {
                for (double y = box[4]; y > top; y -= .04) {
                    if (outside(x, y, z) < .05) { top = y; break; }
                }
            }
        }
        return top + .08;
    }

    // ---- Asking -------------------------------------------------------------

    @Override public double inside(double x, double y, double z) { return -outside(x, y, z); }

    /** About how far outside it a point is. */
    public double outside(double x, double y, double z) {
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < spheres.length; i++) {
            double[] s = spheres[i];
            double dx = x - s[0], dy = y - s[1], dz = z - s[2], least = Math.sqrt(dx * dx + dy * dy + dz * dz) - s[3];
            if (least > nearest + merge) continue;
            double d = parts.get(i).outside(x, y, z);
            if (nearest == Double.MAX_VALUE || merge == 0) nearest = Math.min(nearest, d);
            else {
                double h = Math.max(merge - Math.abs(nearest - d), 0) / merge;
                nearest = Math.min(nearest, d) - h * h * merge * .25;
            }
        }
        if (lumps > 0 && nearest < 3 * lumps) {
            nearest -= lumps * (.7 * noise(x / lumpSize, y / lumpSize, z / lumpSize, seed)
                    + .3 * noise(2.7 * x / lumpSize, 2.7 * y / lumpSize, 2.7 * z / lumpSize, seed + 1));
        }
        if (knobs > 0 && nearest < 3 * lumps) {
            // gullies along where a noise is 0, and hollows
            nearest += .08 * Math.max(0, 1 - Math.abs(noise(2.4 * x, 1.7 * y, 2.4 * z, seed + 2)) / .15);
            for (Part hollow : hollows) nearest = Math.max(nearest, -hollow.outside(x, y, z));
            nearest -= knobs * knob(x, y, z);
        }
        return Math.max(nearest, FOOT - y);
    }

    /** 0 between the knobs to 1 on top of one. Some places have none. */
    private double knob(double x, double y, double z) {
        double some = Math.max(0, Math.min(1, .75 + 1.8 * noise(2.2 * x, 2.2 * y, 2.2 * z, seed + 3)));
        if (some == 0) return 0;
        double u = x / knobSize, v = y / knobSize, w = z / knobSize, nearest = 9;
        int i = (int) Math.floor(u - .5), j = (int) Math.floor(v - .5), k = (int) Math.floor(w - .5);
        for (int c = 0; c < 8; c++) {
            int a = i + (c & 1), b = j + (c >> 1 & 1), d = k + (c >> 2);
            double du = u - a - .5 - .25 * value(a, b, d, seed + 4), dv = v - b - .5 - .25 * value(a, b, d, seed + 5), dw = w - d - .5 - .25 * value(a, b, d, seed + 6);
            nearest = Math.min(nearest, du * du + dv * dv + dw * dw);
        }
        return some * Math.sqrt(Math.max(0, 1 - nearest / .62));
    }

    /** 0 to 1: how near it is to a tip or rim, by the part that is nearest, or to the top of a knob. */
    public double tip(double x, double y, double z) {
        if (knobs > 0) return knob(x, y, z);
        double nearest = Double.MAX_VALUE;
        Part   part    = null;
        for (Part one : parts) {
            double d = one.outside(x, y, z);
            if (d < nearest) {
                nearest = d;
                part    = one;
            }
        }
        return part == null ? 0 : Math.max(0, Math.min(1, part.tip(x, y, z)));
    }

    /** The way out of it at a point of its surface, of length 1. */
    public double[] normal(double x, double y, double z, double step) {
        double nx = outside(x + step, y, z) - outside(x - step, y, z);
        double ny = outside(x, y + step, z) - outside(x, y - step, z);
        double nz = outside(x, y, z + step) - outside(x, y, z - step);
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        return length < 1e-9 ? new double[] {0, 1, 0} : new double[] {nx / length, ny / length, nz / length};
    }

    // ---- Forms --------------------------------------------------------------

    private static double between(SplittableRandom random, double low, double high) { return low + (high - low) * random.nextDouble(); }

    private void ball(double angle, double off, double y, double wide, double high) {
        parts.add(new Ball(off * Math.cos(angle), y, off * Math.sin(angle), wide, high, wide));
    }

    /** Under its overhangs, to all sides. */
    private void hollows(SplittableRandom random, int count, double off) {
        double turn = 2 * Math.PI * random.nextDouble();
        for (int i = 0; i < count; i++) {
            double a = turn + 2 * Math.PI * (i + between(random, -.3, .3)) / count, r = between(random, .13, .22);
            hollows.add(new Ball(off * Math.cos(a), between(random, .08, .3), off * Math.sin(a), r * 1.3, r, r * 1.3));
        }
    }

    private void boulder(SplittableRandom random) {
        parts.add(new Ball(0, .18, 0, .56, between(random, .5, .62), .52));
        int caps = 6 + random.nextInt(3);
        for (int i = 0; i < caps; i++) {
            ball(2 * Math.PI * (i + between(random, -.35, .35)) / caps, between(random, .34, .54), between(random, .24, .62), between(random, .26, .40), between(random, .15, .25));
        }
        for (int i = 0; i < 4; i++) ball(2 * Math.PI * (i + between(random, -.4, .4)) / 4, between(random, .45, .65), 0, between(random, .2, .32), between(random, .14, .24));
        hollows(random, 5, .80);
    }

    private void ledges(SplittableRandom random) {
        double way = 2 * Math.PI * random.nextDouble();
        parts.add(new Ball(0, .2, 0, .46, .72, .44));
        ball(way + Math.PI, .28, .1, .5, .42);
        int ledges = 4 + random.nextInt(2);
        for (int i = 0; i < ledges; i++) {
            double up = (double) i / (ledges - 1);
            ball(way + between(random, -.9, .9), .16 + .24 * up + between(random, 0, .1), .18 + .68 * up, between(random, .42, .56) - .10 * up, between(random, .09, .14));
        }
        for (int i = 0; i < 3; i++) ball(way + between(random, -1.6, 1.6), between(random, .5, .7), 0, between(random, .2, .3), between(random, .14, .26));
        hollows(random, 4, .72);
    }

    private void ridge(SplittableRandom random) {
        for (int i = 0; i < 5; i++) {
            double along = -.66 + .33 * i, high = between(random, .34, .6) * (1 - .35 * along * along);
            parts.add(new Ball(along, .08, between(random, -.14, .14), .34, high, between(random, .28, .38)));
            parts.add(new Ball(along + between(random, -.12, .12), high * between(random, .6, .95), between(random, -.26, .26), between(random, .2, .34),
                    between(random, .1, .16), between(random, .24, .36)));
        }
        hollows(random, 5, .62);
    }

    private void flat(SplittableRandom random) {
        parts.add(new Ball(0, .06, 0, .80, .28, .76));
        int around = 8 + random.nextInt(3);
        for (int i = 0; i < around; i++) {
            ball(2 * Math.PI * (i + between(random, -.35, .35)) / around, between(random, .52, .70), between(random, .16, .28), between(random, .2, .3), between(random, .1, .18));
        }
        hollows.add(new Ball(between(random, -.15, .15), .60, between(random, -.15, .15), .48, .30, .42));
    }

    private void tower(SplittableRandom random) {
        parts.add(new Ball(0, .02, 0, .66, .34, .62));
        double x = 0, z = 0;
        for (int i = 0; i < 5; i++) {
            double wide = between(random, .34, .52) - .03 * i;
            parts.add(new Ball(x, .28 + .27 * i, z, wide, between(random, .17, .25), wide * between(random, .85, 1.1)));
            parts.add(new Ball(x, .28 + .27 * i, z, .28, .3, .28));
            x += between(random, -.15, .15);
            z += between(random, -.15, .15);
        }
        hollows(random, 4, .72);
    }
    private void staghorn(SplittableRandom random, boolean small) {
        merge = .025;
        int stems = small ? 6 : 9;
        for (int i = 0; i < stems; i++) {
            double a = 2 * Math.PI * (i + between(random, -.35, .35)) / stems, off = i % 3 == 0 ? .05 : .16;
            double lean = i % 3 == 0 ? between(random, .1, .4) : between(random, .6, 1.15);
            branch(random, off * Math.cos(a), -.1, off * Math.sin(a), Math.sin(lean) * Math.cos(a), Math.cos(lean), Math.sin(lean) * Math.sin(a),
                    between(random, .36, .46), small ? .075 : .058, 0, small ? 2 : 3);
        }
    }

    private void branch(SplittableRandom random, double x, double y, double z, double dx, double dy, double dz, double length, double thick,
                        int depth, int most) {
        double ex = x + dx * length, ey = Math.max(.04, y + dy * length), ez = z + dz * length;
        double out = Math.hypot(ex, ez);
        if (out > .94) {
            ex *= .94 / out;
            ez *= .94 / out;
        }
        double end = thick * (depth == most ? .55 : .82);
        parts.add(new Stick(x, y, z, ex, ey, ez, thick, end, (double) depth / (most + 1), (depth + 1.0) / (most + 1)));
        if (depth == most) return;
        int forks = depth == most - 1 && random.nextInt(3) == 0 ? 3 : 2;
        double roll = 2 * Math.PI * random.nextDouble();
        for (int i = 0; i < forks; i++) {
            double a = roll + 2 * Math.PI * i / forks, wide = between(random, .4, .75);
            // turned aside, and a little upwards
            double nx = dx + wide * Math.cos(a), ny = dy + .25 + .3 * wide * Math.sin(2 * a), nz = dz + wide * Math.sin(a);
            double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
            branch(random, ex, ey, ez, nx / l, ny / l, nz / l, length * between(random, .62, .84), end, depth + 1, most);
        }
    }

    private void table(SplittableRandom random) {
        merge    = .05;
        lumps    = .016;
        lumpSize = .07;
        int plates = 1 + random.nextInt(3);
        double y = between(random, .3, .45), x = 0, z = 0;
        parts.add(new Stick(0, -.14, 0, 0, y, 0, .20, .13, 0, .1));
        for (int i = 0; i < plates; i++) {
            double r = (i == 0 ? .92 : between(random, .45, .68)), tiltX = between(random, -.12, .12), tiltZ = between(random, -.12, .12);
            parts.add(new Plate(x, y, z, r, .036, .07, tiltX, tiltZ, random.nextInt(9999)));
            double a = 2 * Math.PI * random.nextDouble(), off = between(random, .15, .38);
            double nx = off * Math.cos(a), nz = off * Math.sin(a), up = y + between(random, .2, .32);
            if (i + 1 < plates) parts.add(new Stick(nx, y, nz, nx, up, nz, .10, .08, .1, .2));
            x = nx;
            z = nz;
            y = up;
        }
    }

    private void brain(SplittableRandom random) {
        merge    = .16;
        lumps    = .03;
        lumpSize = .4;
        parts.add(new Ball(0, .08, 0, .84, between(random, .62, .85), between(random, .72, .84)));
        int more = random.nextInt(3);
        for (int i = 0; i < more; i++) {
            double a = 2 * Math.PI * random.nextDouble(), r = between(random, .3, .45);
            parts.add(new Ball(.52 * Math.cos(a), .1, .52 * Math.sin(a), r, r, r));
        }
    }

    private void pillar(SplittableRandom random) {
        merge    = .07;
        lumps    = .022;
        lumpSize = .13;
        parts.add(new Ball(0, 0, 0, .7, .22, .66));
        int columns = 11 + random.nextInt(6);
        double high = between(random, 1.1, 1.5);
        for (int i = 0; i < columns; i++) {
            double off = .68 * Math.sqrt((i + .5) / columns), a = 2.399963 * i + between(random, -.3, .3);
            double x = off * Math.cos(a), z = off * Math.sin(a), y = high * (1 - .7 * off * off) * between(random, .65, 1), r = between(random, .095, .14);
            parts.add(new Stick(x, -.05, z, x * 1.22, y, z * 1.22, r * .85, r, 0, 1));
        }
    }

    private void lettuce(SplittableRandom random) {
        merge = .02;
        int leaves = 9 + random.nextInt(4);
        parts.add(new Ball(0, 0, 0, .4, .2, .4));
        for (int i = 0; i < leaves; i++) {
            double a = 2.399963 * i + between(random, -.3, .3), off = .62 * Math.sqrt((i + .3) / leaves), r = between(random, .34, .5);
            // the outer leaves are lower
            parts.add(new Leaf(off * Math.cos(a), r - .1, off * Math.sin(a), r, .024, Math.cos(a), Math.sin(a),
                    between(random, .5, .72) * (1 - .45 * off), random.nextInt(9999)));
        }
    }

    private void fan(SplittableRandom random) {
        merge = .03;
        int fans = 1 + random.nextInt(3);
        double way = Math.PI * random.nextDouble();
        parts.add(new Ball(0, -.02, 0, .2, .14, .2));
        for (int i = 0; i < fans; i++) {
            double r = i == 0 ? between(random, 1.15, 1.35) : between(random, .7, .95), a = way + between(random, -.45, .45);
            parts.add(new Fan(between(random, -.12, .12), .02, between(random, -.12, .12), a, r, .030, 9 + random.nextInt(4), random.nextInt(9999)));
        }
    }

    private void tubes(SplittableRandom random) {
        merge = .05;
        parts.add(new Ball(0, -.02, 0, .45, .16, .45));
        int tubes = 6 + random.nextInt(4);
        for (int i = 0; i < tubes; i++) {
            double off = .5 * Math.sqrt((i + .3) / tubes), a = 2.399963 * i + between(random, -.3, .3), lean = 1.5;
            double x = off * Math.cos(a), z = off * Math.sin(a), y = between(random, .6, 1.5) * (1 - .5 * off), r = between(random, .11, .16);
            parts.add(new Tube(x, 0, z, x * lean, y, z * lean, r * .75, r));
        }
    }

    // ---- Parts --------------------------------------------------------------

    /** From a to b, as thick as given at both ends, which are round. */
    private record Stick(double ax, double ay, double az, double bx, double by, double bz, double thickA, double thickB, double tipA, double tipB)
            implements Part {

        private double along(double x, double y, double z) {
            double ux = bx - ax, uy = by - ay, uz = bz - az;
            return Math.max(0, Math.min(1, ((x - ax) * ux + (y - ay) * uy + (z - az) * uz) / (ux * ux + uy * uy + uz * uz)));
        }

        @Override public double outside(double x, double y, double z) {
            double t = along(x, y, z), dx = x - ax - (bx - ax) * t, dy = y - ay - (by - ay) * t, dz = z - az - (bz - az) * t;
            return Math.sqrt(dx * dx + dy * dy + dz * dz) - (thickA + (thickB - thickA) * t);
        }

        @Override public double tip(double x, double y, double z) { return tipA + (tipB - tipA) * along(x, y, z); }

        @Override public double[] sphere() {
            double half = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az)) / 2;
            return new double[] {(ax + bx) / 2, (ay + by) / 2, (az + bz) / 2, half + Math.max(thickA, thickB)};
        }
    }

    private record Ball(double cx, double cy, double cz, double rx, double ry, double rz) implements Part {

        @Override public double outside(double x, double y, double z) {
            double dx = (x - cx) / rx, dy = (y - cy) / ry, dz = (z - cz) / rz, unit = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (unit < 1e-6) return -Math.min(rx, Math.min(ry, rz));
            dx /= rx;
            dy /= ry;
            dz /= rz;
            double steep = Math.sqrt(dx * dx + dy * dy + dz * dz);
            // exact at the surface only, and never more than how far off it can be at the least
            return unit < 1 ? (unit - 1) * Math.min(rx, Math.min(ry, rz)) : unit * (unit - 1) / steep;
        }

        @Override public double tip(double x, double y, double z) { return .5 + .5 * (y - cy) / ry; }
        @Override public double[] sphere() { return new double[] {cx, cy, cz, Math.max(rx, Math.max(ry, rz))}; }
    }

    /** A thin round plate with a ragged rim that is a little higher than its middle. */
    private record Plate(double cx, double cy, double cz, double radius, double thick, double dish, double tiltX, double tiltZ, int seed)
            implements Part {

        private double rim(double x, double z) {
            double a = Math.atan2(z - cz, x - cx), u = 1.6 * Math.cos(a), v = 1.6 * Math.sin(a);
            return radius * (.88 + .16 * noise(u, v, 0, seed) + .07 * noise(3.5 * u, 3.5 * v, 0, seed + 1));
        }

        @Override public double outside(double x, double y, double z) {
            double out = Math.hypot(x - cx, z - cz), share = Math.min(1.1, out / radius);
            double high = Math.abs(y - cy - tiltX * (x - cx) - tiltZ * (z - cz) - dish * share * share) - thick * (1.25 - .5 * share);
            double wide = out - rim(x, z);
            return .82 * (Math.hypot(Math.max(wide, 0), Math.max(high, 0)) + Math.min(0, Math.max(wide, high)));
        }

        @Override public double tip(double x, double y, double z) {
            double share = Math.hypot(x - cx, z - cz) / rim(x, z);
            return Math.pow(Math.min(1, share), 6);
        }

        @Override public double[] sphere() { return new double[] {cx, cy, cz, radius * 1.12 + dish}; }
    }

    /** Part of a thin bowl that opens upwards, with a wavy rim, to one side of its middle. */
    private record Leaf(double cx, double cy, double cz, double radius, double thick, double wayX, double wayZ, double top, int seed)
            implements Part {

        private double rim(double x, double z) {
            double a = Math.atan2(z - cz, x - cx);
            return top + .07 * noise(3 * Math.cos(a), 3 * Math.sin(a), 0, seed) + .03 * noise(8 * Math.cos(a), 8 * Math.sin(a), 0, seed);
        }

        @Override public double outside(double x, double y, double z) {
            double dx = x - cx, dy = Math.min(0, y - cy), dz = z - cz, out = Math.hypot(dx, dz);
            // straight up from its widest, and waved
            double wave = .03 * noise(5 * x, 3 * y, 5 * z, seed);
            double skin = Math.abs(Math.sqrt(dx * dx + dy * dy + dz * dz) - radius + wave) - thick;
            double side = .1 * out - (dx * wayX + dz * wayZ);
            return .8 * Math.max(Math.max(skin, y - rim(x, z)), side);
        }

        @Override public double tip(double x, double y, double z) { return Math.pow(Math.max(0, Math.min(1, y / rim(x, z))), 3); }
        @Override public double[] sphere() { return new double[] {cx, cy, cz, Math.hypot(radius, top) + .1}; }
    }

    /** A thin upright fan with slits between its ribs. */
    private record Fan(double cx, double cy, double cz, double way, double radius, double thick, int ribs, int seed) implements Part {

        private double along(double x, double z) { return (x - cx) * Math.cos(way) + (z - cz) * Math.sin(way); }

        private double rim(double angle) { return radius * (.78 + .24 * noise(1.6 * angle, 0, 0, seed) + .1 * noise(6 * angle, 0, 0, seed + 1)); }

        @Override public double outside(double x, double y, double z) {
            double u = along(x, z), v = -(x - cx) * Math.sin(way) + (z - cz) * Math.cos(way), up = y - cy, r = Math.hypot(u, up);
            double angle = Math.atan2(u, Math.max(up, 1e-6));
            double sheet = Math.max(Math.abs(v + .05 * Math.sin(3 * u)) - thick, r - rim(angle));
            sheet = Math.max(sheet, Math.abs(angle) * r - 1.25 * r);
            // the slits bend a little, and end before the foot
            double step = 2.5 / ribs, bent = angle + .1 * noise(4 * r, angle * 2, 0, seed + 2);
            double off  = Math.abs(bent - step * Math.round(bent / step)) * r;
            double slit = Math.min(.04 * r / radius, .5 * (r - .3 * radius)) - off;
            return .8 * Math.max(sheet, slit);
        }

        @Override public double tip(double x, double y, double z) {
            double r = Math.hypot(along(x, z), y - cy);
            return Math.pow(Math.min(1, r / radius), 2);
        }

        @Override public double[] sphere() { return new double[] {cx, cy + radius / 2, cz, radius * 1.05}; }
    }

    /** As a {@link Stick}, cut off square and hollow at b. */
    private record Tube(double ax, double ay, double az, double bx, double by, double bz, double thickA, double thickB) implements Part {

        @Override public double outside(double x, double y, double z) {
            double ux = bx - ax, uy = by - ay, uz = bz - az, l = Math.sqrt(ux * ux + uy * uy + uz * uz);
            double t = ((x - ax) * ux + (y - ay) * uy + (z - az) * uz) / l, held = Math.max(0, Math.min(l, t));
            double dx = x - ax - ux / l * t, dy = y - ay - uy / l * t, dz = z - az - uz / l * t, off = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double thick = thickA + (thickB - thickA) * held / l;
            double body = Math.max(off - thick, Math.max(t - l, -t - .1)), hole = Math.max(off - thick * .62, .35 * l - t);
            return Math.max(body, -hole);
        }

        @Override public double tip(double x, double y, double z) {
            double ux = bx - ax, uy = by - ay, uz = bz - az;
            return Math.pow(Math.max(0, Math.min(1, ((x - ax) * ux + (y - ay) * uy + (z - az) * uz) / (ux * ux + uy * uy + uz * uz))), 3);
        }

        @Override public double[] sphere() {
            double half = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az)) / 2;
            return new double[] {(ax + bx) / 2, (ay + by) / 2, (az + bz) / 2, half + Math.max(thickA, thickB) + .1};
        }
    }

    // ---- Noise --------------------------------------------------------------

    /** Smooth, -1 to 1, one value to a unit. */
    private static double noise(double x, double y, double z, int seed) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        double u = x - i, v = y - j, w = z - k;
        u *= u * (3 - 2 * u);
        v *= v * (3 - 2 * v);
        w *= w * (3 - 2 * w);
        double sum = 0;
        for (int c = 0; c < 8; c++) {
            sum += ((c & 1) == 0 ? 1 - u : u) * ((c & 2) == 0 ? 1 - v : v) * ((c & 4) == 0 ? 1 - w : w)
                    * value(i + (c & 1), j + (c >> 1 & 1), k + (c >> 2), seed);
        }
        return sum;
    }

    private static double value(int i, int j, int k, int seed) {
        int h = i * 0x27D4EB2D ^ j * 0x165667B1 ^ k * 0x9E3779B1 ^ seed * 0x85EBCA77;
        h = (h ^ h >>> 15) * 0x2C1B3C6D;
        h = (h ^ h >>> 12) * 0x297A2D39;
        return (h ^ h >>> 15) * 0x1p-31;
    }
}
