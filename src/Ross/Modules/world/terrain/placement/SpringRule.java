package Ross.Modules.world.terrain.placement;

import Ross.Modules.rock.RockKind;
import Ross.Modules.rock.RockSize;
import Ross.Modules.world.terrain.surface.SurfaceProbe;

import java.util.List;

/**
 * The shaft of a spring: pieces of cliff stand all round it with their faces inwards, one course on the other from the rim down to
 * the floor, and leave open where the stream runs out. On the rim lie smaller rocks.
 */
public final class SpringRule implements RockRule {

    /** How much the water has to be such a pool, of 1. */
    static final double POOL = .45;
    /** Metres from it up to which no other rule lays anything. */
    static final double ITS_OWN = 7;

    /** Metres a side of the squares that are asked for a spring: a whole part of a region, and of the squares of rocks. */
    private static final double SITE = 32;
    /** How large the pieces of the wall are, by half the width of the pool. */
    private static final double SCALE = .031;
    /** Metres that a course reaches into the pool, by half how deep its rocks are. */
    private static final double JUTS = .82;
    /** Share of a piece's width that is seen beside the next. */
    private static final double SEEN = .68;
    /** Metres that the upper course stands above the water at least, above the ground behind it, and more by chance. */
    private static final double RIM = 1.5, OVER_GROUND = .25, RIM_MORE = 1.1;
    /** Metres from the edge of the water at which that ground is looked at. */
    private static final double BEHIND = 3;
    /** Share of a course's height from its top to that of the next. */
    private static final double COURSE = .80;
    /** Metres below the water at which the wall under the way out begins. */
    private static final double SILL = 1.7;
    /** At how many places round the pool the way out is looked for, and metres from its edge. */
    private static final int LOOKS = 72;
    private static final double LOOKED_AT = 3;
    /** Cliff faces alone. */
    private static final double[] FACES = {0, 0, 0, 0, 0, 1};

    /** Metres from the edge between which the loose rocks lie, and the share of the spots there that get one. */
    private static final double LOOSE_FROM = 1, LOOSE_TO = 5.5, MEDIUM = .42, SMALL = .50;
    /** Boulder, slab, tall, broken, cluster, face. */
    private static final double[] LOOSE = {4, .6, 0, 2, 0, 0};

    @Override
    public void place(Spot spot, List<PlacedRock> out) {
        if (spot.welling < POOL || spot.water < LOOSE_FROM || spot.water > LOOSE_TO) return;
        boolean medium = spot.size == RockSize.MEDIUM;
        if (!medium && spot.size != RockSize.SMALL || spot.random(170) >= (medium ? MEDIUM : SMALL)) return;
        double scale = medium ? .22 + .24 * spot.random(171) : .35 + .60 * spot.random(171);
        Laying.lay(spot, Laying.pick(spot, LOOSE, 172), Laying.fallen(spot, .3, 173), scale, .28 + .16 * spot.random(174), out);
    }

    @Override public boolean celled(RockSize size)   { return size == RockSize.HUGE; }
    @Override public double  cellSpan(RockSize size) { return SITE; }

    @Override
    public void cell(Spot spot, long i, long j, List<PlacedRock> out) {
        double[] spring = new double[5];
        if (!spot.ground.probe.spring(i * SITE, j * SITE, SITE, spring)) return;
        double x = spring[0], z = spring[1], radius = spring[2], level = spring[3], floor = level - spring[4];
        double[] wayOut = wayOut(spot.ground.probe, x, z, radius, level);

        spot.key = Hash.of(spot.seed, 175, i, j);
        spot.moveTo(x, z);
        double wide = Laying.half(face(spot, 0))[0] * SCALE * radius, tall = 2 * Laying.half(face(spot, 0))[1] * SCALE * radius;
        double each = 2 * Math.asin(Math.min(.9, SEEN * wide / radius)), half = each / 2;

        // the upper course goes from one side of the way out round to the other
        double from = wayOut[0] + wayOut[1] + half, round = 2 * Math.PI - 2 * (wayOut[1] + half);
        int count = Math.max(2, (int) Math.ceil(round / each) + 1), n = 0;
        for (int k = 0; k < count; k++) {
            double angle = from + round * k / (count - 1);
            spot.ground.probe.moveTo(x + (radius + BEHIND) * Math.cos(angle), z + (radius + BEHIND) * Math.sin(angle));
            double top = Math.max(level + RIM, spot.ground.probe.height() + OVER_GROUND) + RIM_MORE * spot.random(180 + n);
            wall(spot, x, z, radius, angle, top, n++, out);
        }
        wall(spot, x, z, radius, wayOut[0], level - SILL, n++, out);
        // those below stand under the gaps of the one above
        int all = (int) Math.ceil(2 * Math.PI / each);
        double top = level + RIM - COURSE * tall;
        for (int course = 1; top > floor + .15 * tall && course < 4; course++, top -= COURSE * tall) {
            for (int k = 0; k < all; k++) {
                wall(spot, x, z, radius, wayOut[0] + 2 * Math.PI * (k + .5 * course) / all, top + .12 * tall * spot.random(180 + n), n++, out);
            }
        }
    }

    private static RockKind face(Spot spot, int n) { return Laying.pick(spot, FACES, 300 + n); }

    /** One piece of the wall, at an angle from the pool's middle, with its face towards that. */
    private static void wall(Spot spot, double x, double z, double radius, double angle, double top, int n, List<PlacedRock> out) {
        RockKind kind  = face(spot, n);
        double   scale = SCALE * radius * (.94 + .14 * spot.random(400 + n));
        double[] half  = Laying.half(kind);
        double   away  = radius + half[2] * scale * (1 - JUTS) + .06 * radius * (spot.random(500 + n) - .5);
        double   outX  = Math.cos(angle), outZ = Math.sin(angle), lean = .05 + .08 * spot.random(600 + n);
        double[] turn  = Laying.turn(Math.atan2(-outX, -outZ) + .24 * (spot.random(700 + n) - .5), lean * outX, lean * outZ);
        double[] up    = Laying.rotate(turn, 0, 2 * half[1] * scale, 0);
        out.add(new PlacedRock(kind, x + away * outX - up[0] / 2, top - up[1], z + away * outZ - up[2] / 2, turn, scale, RockPacking.soil(spot.soil, 0)));
    }

    /** The direction in which the stream leaves, in radians, and half of how wide that is. */
    private static double[] wayOut(SurfaceProbe probe, double x, double z, double radius, double level) {
        double alongX = 0, alongZ = 0;
        int    open   = 0;
        for (int k = 0; k < LOOKS; k++) {
            double angle = 2 * Math.PI * k / LOOKS, c = Math.cos(angle), s = Math.sin(angle);
            probe.moveTo(x + (radius + LOOKED_AT) * c, z + (radius + LOOKED_AT) * s);
            if (probe.height() > level + .1) continue;
            alongX += c;
            alongZ += s;
            open++;
        }
        return new double[] {Math.atan2(alongZ, alongX), Math.min(1, Math.PI * open / LOOKS)};
    }
}