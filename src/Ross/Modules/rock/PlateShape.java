package Ross.Modules.rock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static Ross.Modules.rock.RockRelief.clamp01;
import static Ross.Modules.rock.RockRelief.hash;
import static Ross.Modules.rock.RockRelief.mix;
import static Ross.Modules.rock.RockRelief.noise3;

/**
 * A plate of bedded rock, to be bent onto a mountain: one wall, finished as it is, with no relief put on it afterwards.
 *
 * <p>The front is a height over the face, towards +z, above a flat back. Beds of very uneven thickness run across it,
 * folding gently, wedging out, and here and there with no line between them. They are broken by oblique joints of two
 * directions, which also bound the large planes where a wedge has slid out. Towards all four sides the front sinks
 * below the ground along a ragged outline, so that plates which overlap run into each other.
 *
 * <p>Steps in the front are ramps about as wide as a grid cell, as a sheer step on a slant would come out as a stair.
 *
 * <p>Of the {@link RockSettings} it reads the width ({@code size}), the height as a share of it ({@code tall}), and of
 * the relief the thickness and step of the beds, the width and step of the blocks and the size of the joints.
 */
final class PlateShape extends RockShape {

    /** Height in this space of the middle of the face, far enough up that nothing counts as below the ground. */
    static final double MIDDLE = 200;
    /** z of the flat back; the ground is at 0. */
    static final double BACK = -6;
    /** No point of the front stands farther out than this. */
    private static final double FRONT = 9;
    /** How far out the middle bed stands. */
    private static final double BASE = 4.3;
    /** How far below the ground the sides end. */
    private static final double SUNK = -4;
    /** The least a bed or buttress stands out, clefts apart: below the ground it would be a hole in the wall. */
    private static final double LEAST = 1.8;
    /** How far out the bottom of the deepest cleft stays. */
    private static final double CLEFT_FLOOR = .4;
    /** Height of the recess under a bed line, and its greatest depth. */
    private static final double NOTCH = 1.7, NOTCH_DEPTH = 2;
    /** Width of the ramp of a step. */
    private static final double RAMP = 1.3;
    /** Greatest width of the half sunk band inside the outline. */
    private static final double BAND = 8;

    /** The border between a bed and the one below it; from gap0 to gap1 there is no line to see. */
    private record Border(double y, double slope, double gap0, double gap1) { }

    /** An oblique break through the beds first to last, at x where it passes the height v. */
    private record Break(double x, double v, double slope, int first, int last, boolean open) {
        double at(double height) {
            return x + slope * (height - v);
        }
    }

    /** A block between two breaks of a bed, set forward by step, its face slanting about (x, v). */
    private record Block(double x, double v, double step, double slantX, double slantY) { }

    private record Bed(double step, double tone, Break[] breaks, Block[] blocks) { }

    /** A part of the face that stands out or falls back, over some beds. */
    private record Buttress(double x, double half, double lean, double v0, double v1, double step) { }

    /** A narrow deep cleft across some beds. */
    private record Joint(double x, double lean, double v0, double v1) { }

    /**
     * A broken face: a slanting plane, falling away by (fallX, fallY) from z at (x, v), which cuts off whatever stands
     * in front of it within a lozenge between breaks of the two directions.
     */
    private record Facet(double x, double v, double halfA, double halfB, double z, double fallX, double fallY) { }

    private final int        seed;
    private final double     halfWidth, halfHeight, jointWidth, jointDepth;
    /** Metres across per metre up of the two directions of breaking, one leaning right and one left. */
    private final double     slopeA, slopeB;
    private final Border[]   borders;
    private final Bed[]      beds;
    private final Buttress[] buttresses;
    private final Joint[]    joints;
    private final Facet[]    facets;

    // of the last point asked about
    private double tone, crack;

    private PlateShape(RockSettings settings, double halfWidth, double halfHeight) {
        super(-halfWidth - 2, MIDDLE - halfHeight - 2, BACK - 1, halfWidth + 2, MIDDLE + halfHeight + 2, FRONT + 1);
        RockSettings.Relief r = settings.relief();
        this.seed       = settings.seed();
        this.halfWidth  = halfWidth;
        this.halfHeight = halfHeight;
        this.jointWidth = r.crackWidth();
        this.jointDepth = r.crackDepth();
        this.slopeA     = Math.tan(Math.toRadians(random(0, 0, 22, 40)));
        this.slopeB     = -Math.tan(Math.toRadians(random(0, 1, 22, 40)));
        this.borders    = borders(r);
        this.beds       = beds(r);
        this.buttresses = buttresses();
        this.joints     = joints();
        this.facets     = facets();
    }

    static PlateShape of(RockSettings settings) {
        double halfWidth = settings.size() / 2;
        return new PlateShape(settings, halfWidth, halfWidth * settings.body().tall());
    }

    private double random(int i, int j, double low, double high) {
        return mix(low, high, hash(i, j, 51, seed));
    }

    // ---------- the parts ----------

    /** The first is the foot of the lowest bed. */
    private Border[] borders(RockSettings.Relief r) {
        List<Border> all = new ArrayList<>();
        all.add(new Border(-halfHeight - 30, 0, 0, 0));
        double thickness = r.layerSize();
        for (double y = -halfHeight + thickness * random(0, 2, .3, 1.1); y < halfHeight - 4; ) {
            int k = all.size();
            double from = random(k, 3, -halfWidth, halfWidth * .5);
            double length = random(k, 4, 0, 1) < .35 ? random(k, 5, 20, 40) : 0;
            all.add(new Border(y, random(k, 6, -.09, .09), from, from + length));
            double u = random(k, 7, 0, 1);
            y += thickness * (.35 + 1.45 * u * u);
        }
        return all.toArray(Border[]::new);
    }

    private Bed[] beds(RockSettings.Relief r) {
        Bed[] all = new Bed[borders.length];
        List<Break> breaks = new ArrayList<>();
        double step = 0;
        for (int k = 0; k < all.length; k++) {
            double top = k + 1 < all.length ? borders[k + 1].y() : halfHeight;
            double middle = (Math.max(-halfHeight, borders[k].y()) + top) / 2;

            // breaks from below run on; new ones fill what is left too wide, so that no two beds are cut alike
            List<Break> here = new ArrayList<>();
            for (Break b : breaks) if (b.first() <= k && k <= b.last()) here.add(b);
            here.sort(Comparator.comparingDouble(b -> b.at(middle)));
            double x = -halfWidth - random(k, 8, 0, r.blockSize());
            for (int i = 0, added = 0; x < halfWidth; ) {
                double next = i < here.size() ? here.get(i).at(middle) : halfWidth + r.blockSize();
                if (next - x > r.blockSize() * 1.25) {
                    int n = 100 * (k + 1) + added++;
                    x += r.blockSize() * random(n, 9, .6, 1.1);
                    double slope = (random(n, 10, 0, 1) < .72 ? slopeA : slopeB) * random(n, 11, .85, 1.15);
                    breaks.add(new Break(x, middle, slope, k, k + (int) random(n, 12, 0, 2.9),
                            random(n, 13, 0, 1) < .08));
                } else {
                    x = Math.max(x, next);
                    i++;
                }
            }
            here.clear();
            for (Break b : breaks) if (b.first() <= k && k <= b.last()) here.add(b);
            here.sort(Comparator.comparingDouble(b -> b.at(middle)));

            // each bed stands clearly forward of the one below or behind it, and none strays far
            double change = r.layer() * random(k, 14, .5, 1.5) * (random(k, 15, 0, 1) < .5 ? -1 : 1);
            if (Math.abs(step + change) > r.layer()) change = -change;
            step = Math.max(-r.layer(), Math.min(r.layer(), step + change));

            Block[] blocks = new Block[here.size() + 1];
            double set = 0;
            for (int n = 0; n < blocks.length; n++) {
                int id = 100 * (k + 1) + 50 + n;
                double left = n == 0 ? -halfWidth : here.get(n - 1).at(middle);
                double right = n == here.size() ? halfWidth : here.get(n).at(middle);
                // neighbours often stay in one plane, so that the bed is read before its blocks
                if (n == 0 || random(id, 16, 0, 1) > .4) set = r.block() * random(id, 17, -.65, .65);
                blocks[n] = new Block((left + right) / 2, middle, set, random(id, 18, -.03, .03),
                        random(id, 19, -.05, .05));
            }
            all[k] = new Bed(step, random(k, 20, 0, 1), here.toArray(Break[]::new), blocks);
        }
        return all;
    }

    private Buttress[] buttresses() {
        Buttress[] all = new Buttress[2 + (int) random(0, 21, 0, 2)];
        for (int i = 0; i < all.length; i++) {
            // one stands out, the next is a recess, each in its own part of the width
            double x = halfWidth * (-.55 + 1.1 * (i + random(i, 22, .2, .8)) / all.length);
            double v = halfHeight * random(i, 23, -.6, .6), height = random(i, 24, 10, 25);
            all[i] = new Buttress(x, halfWidth * random(i, 25, .14, .28), i % 2 == 0 ? slopeA : slopeB,
                    v - height, v + height, i % 2 == 0 ? 2.4 : -2.6);
        }
        return all;
    }

    private Joint[] joints() {
        Joint[] all = new Joint[1];
        for (int i = 0; i < all.length; i++) {
            double v = halfHeight * random(i, 26, -.5, .5), height = random(i, 27, 14, 30);
            all[i] = new Joint(halfWidth * random(i, 28, -.45, .45), .6 * slopeA, v - height, v + height);
        }
        return all;
    }

    private Facet[] facets() {
        Facet[] all = new Facet[4 + (int) random(0, 30, 0, 2.9)];
        int columns = (all.length + 1) / 2;
        int turn = (int) random(0, 31, 0, 4);
        for (int i = 0; i < all.length; i++) {
            double x = halfWidth * .8 * (-1 + 2 * (i / 2 + random(i, 32, .1, .9)) / columns);
            double v = halfHeight * (i % 2 == 0 ? -1 : 1) * random(i, 33, .05, .65);
            // facing up, sideways, down and the other way in turn
            double facing = Math.PI / 2 * (i + turn) + random(i, 34, -.5, .5);
            double fall = Math.tan(Math.toRadians(random(i, 35, 18, 38)));
            all[i] = new Facet(x, v, random(i, 36, 6, 11), random(i, 37, 6, 11), random(i, 38, 2, 3.8),
                    fall * Math.cos(facing), fall * Math.sin(facing));
        }
        return all;
    }

    // ---------- the surface ----------

    /** Height of the foot of bed k at x. */
    private double border(int k, double x) {
        Border b = borders[k];
        // the fold is common to all, the rest makes beds swell and pinch out
        return b.y() + b.slope() * x + 3.5 * noise3(x / 55, 0, 0, seed + 3) + 3 * noise3(x / 27, k * 7.3, 0, seed + 4);
    }

    private boolean drawn(int k, double x, double v) {
        double along = x + slopeA * v;
        return along < borders[k].gap0() || along > borders[k].gap1();
    }

    /** 0 to 1 as {@code inside} goes from just outside to just inside an edge. */
    private static double ramp(double inside) {
        return clamp01(inside / RAMP + .5);
    }

    /** How far the outline is drawn in at a place along one of the four sides: straight runs between random points. */
    private double inset(int side, double along) {
        double at = along / 11 + random(side, 39, 0, 1);
        int i = (int) Math.floor(at);
        return mix(random(i, 40 + side, 0, 11), random(i + 1, 40 + side, 0, 11), at - i);
    }

    @Override
    double inside(double x, double y, double z) {
        double v = y - MIDDLE;
        // the bed this point is in, and the nearest lines below and above that can be seen
        int k = 0;
        double below = -halfHeight - 30, above = halfHeight + 30, edge = below;
        for (int j = 1; j < borders.length; j++) {
            edge = Math.max(edge, border(j, x));
            if (!drawn(j, x, v)) continue;
            if (v < edge) {
                above = edge;
                break;
            }
            k = j;
            below = edge;
        }
        Bed bed = beds[k];
        // breaks are not ruled lines
        double across = x + 1.1 * noise3(x / 13, v / 9, 1, seed + 5);

        double front = BASE + bed.step() + face(bed.blocks()[0], x, v);
        double cut = 0;
        for (int i = 0; i < bed.breaks().length; i++) {
            Break b = bed.breaks()[i];
            double past = across - b.at(v);
            front += (face(bed.blocks()[i + 1], x, v) - face(bed.blocks()[i], x, v)) * ramp(past);
            if (b.open()) cut = Math.max(cut, ramp(1 - Math.abs(past)));
        }
        for (Buttress b : buttresses) {
            double inside = b.half() - Math.abs(across - b.x() - b.lean() * (v - b.v0()) * .6);
            front += b.step() * ramp(inside) * ramp(Math.min(v - b.v0(), b.v1() - v));
        }

        // the rim of a ledge is sharp in one place and broken back in the next
        // otherwise its upper edge stands proud, which is what marks a bed from far off
        front += 1.4 * clamp01(1 - (above - v) / 7);
        double wear = Math.min(3.5, Math.max(0, 9 * noise3((x - slopeA * v) / 8, k * 5.1, 2, seed + 6) - 1));
        double high = 2 + wear;
        if (above - v < high) front -= wear * clamp01(1.6 * (1 - (above - v) / high));
        double under = NOTCH_DEPTH * clamp01(.85 + 1.5 * noise3(x / 15, k * 3.7, 3, seed + 7));
        cut = Math.max(cut, under * clamp01(1.5 * (NOTCH - (v - below))));

        front = Math.max(LEAST, Math.min(FRONT, front) - cut);
        for (Facet f : facets) {
            double dx = x - f.x(), dv = v - f.v();
            double outA = (Math.abs(across - f.x() - slopeA * dv) - f.halfA()) / Math.hypot(1, slopeA);
            double outB = (Math.abs(across - f.x() - slopeB * dv) - f.halfB()) / Math.hypot(1, slopeB);
            double out = Math.max(0, Math.max(outA, outB));
            double plane = Math.max(1, f.z() - f.fallX() * dx - f.fallY() * dv) + 4 * out;
            if (plane < front) {
                front = plane;
                cut = 0;
            }
        }
        double cleft = 0;
        for (Joint j : joints) {
            double inside = jointWidth / 2 - Math.abs(across - j.x() - j.lean() * v);
            cleft = Math.max(cleft, jointDepth * ramp(inside) * ramp(Math.min(v - j.v0(), j.v1() - v)));
        }
        front = Math.max(CLEFT_FLOOR, front - cleft);

        // inside the outline there is a half sunk band, and then the sunk rim
        int side = x < 0 ? 0 : 1, end = v < 0 ? 2 : 3;
        double fromSide = halfWidth - Math.abs(x), fromEnd = halfHeight - Math.abs(v);
        double within = Math.min(fromSide - inset(side, v) - random(k, 45 + side, 0, 4), fromEnd - inset(end, x));
        double half = mix(SUNK, front, .7);
        front = Math.min(front, Math.min(SUNK + 5 * Math.max(0, within),
                half + 5 * Math.max(0, within - BAND * clamp01(.5 + 1.5 * noise3(x / 14, v / 14, 4, seed + 8)))));

        tone  = clamp01(.25 + bed.tone() * .5);
        crack = clamp01(Math.max(cut, cleft) / 2.5);
        return Math.min(Math.min(front - z, z - BACK), Math.min(fromSide, fromEnd));
    }

    /** How far the face of a block stands before its bed at a point. */
    private static double face(Block block, double x, double v) {
        return block.step() + block.slantX() * (x - block.x()) + block.slantY() * (v - block.v());
    }

    @Override
    boolean finished() {
        return true;
    }

    @Override
    double tone() {
        return tone;
    }

    @Override
    double crack() {
        return crack;
    }
}
