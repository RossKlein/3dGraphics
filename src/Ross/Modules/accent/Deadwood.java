package Ross.Modules.accent;

import Ross.Modules.accent.Accent.Damp;
import Ross.Modules.accent.Accent.Sort;
import Ross.Modules.accent.Accent.Warmth;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.Foliage;
import Ross.Modules.tree.Limb;
import Ross.Modules.tree.V;

import java.util.List;

import static Ross.Modules.world.terrain.region.Biome.*;
/** Fallen trunks, branches, stumps and driftwood. */
final class Deadwood {

    // ---- Pictures ----------------------------------------------------------

    private static final Picture WITHERED = new Picture("deadwood-leaves",  2, .44f, Deadwood::witheredLeaves);
    private static final Picture LITTER   = new Picture("deadwood-litter",  3, .80f, Deadwood::litter);
    private static final Picture TWIGS    = new Picture("deadwood-twigs",   1, .60f, Deadwood::bareTwigs);
    private static final Picture FERN     = new Picture("deadwood-fern",    1, .50f, Deadwood::logFern);
    private static final Picture SAPLING  = new Picture("deadwood-sapling", 1, .40f, Deadwood::saplingTwig);

    static final List<Picture> PICTURES = List.of(WITHERED, LITTER, TWIGS, FERN, SAPLING);

    private static final int[] BROWNS = {0x845A30, 0x9E7440, 0x684628, 0xB08A50, 0x8C5E32};

    /** Three twigs from one point with dead leaves, curled and of several browns. */
    private static void witheredLeaves(Painting p) {
        Foliage.Form form = new Foliage.Form(.6f, .7f, .06f, 7, .5f, .0016f, .16f);
        for (int k = 0; k < 3; k++) {
            Bunch.stem(p, 8, .33f - .05f * Math.abs(k - 1), .007f, 0x5E4634, 1.2f, (k - 1) * 1.7f, (on, x, y, heading, z, s) -> {
                float length = on.range(.090f, .130f) * (1 - .25f * s);
                Foliage.leaf(on, x, y, heading + on.range(-.4f, .4f), length, length * on.range(.42f, .62f), on.range(-.22f, .22f), form, z + on.range(0, .03f),
                        on.vary(on.pick(BROWNS), .16f, .05f), 0xC8A068);
            });
        }
    }

    /** Leaves that have fallen, lying one by one and in small drifts. */
    private static void litter(Painting p) {
        Foliage.Form form = new Foliage.Form(.6f, .7f, .06f, 7, .5f, .0012f, .14f);
        for (int k = 0; k < 120; k++) {
            float a = p.angle(), r = .40f * p.metres * (float) Math.pow(p.range(0, 1), .85), length = p.range(.075f, .115f);
            float x = p.metres / 2 + r * Bunch.cos(a), y = p.metres / 2 + r * Bunch.sin(a), heading = p.angle();
            Foliage.leaf(p, x - length / 2 * Bunch.cos(heading), y - length / 2 * Bunch.sin(heading), heading, length, length * p.range(.36f, .52f),
                    p.range(-.2f, .2f), form, .005f + .0006f * k, p.vary(p.pick(BROWNS), .2f, .05f), 0xB48C58);
        }
    }

    /** The thin end of a branch without leaves, forked again and again. */
    private static void bareTwigs(Painting p) {
        for (int k = -1; k <= 1; k++) fork(p, p.metres / 2, 0, Bunch.UP + k * .42f, .27f - .04f * Math.abs(k), .015f, 3, .03f);
    }

    private static void fork(Painting p, float x, float y, float heading, float length, float width, int more, float z) {
        int   colour = p.vary(0x86705A, .12f, .03f);
        float bend = p.range(-.35f, .35f);
        Strokes.blade(p, x, y, heading, length, width, bend, z, z + .01f, 0, 0, .35f, colour, colour);
        if (more == 0) return;
        for (int k = 0; k < 4; k++) {
            float t = .30f + .23f * k, side = k % 2 == 0 ? 1 : -1;
            fork(p, x + t * length * Bunch.cos(heading), y + t * length * Bunch.sin(heading), heading + side * p.range(.4f, .8f), length * p.range(.42f, .62f), width * .62f,
                    more - 1, z - .003f);
        }
    }

    /** A frond with one row of leaflets at each side, as of the ferns that grow on wood. */
    private static void logFern(Painting p) {
        Foliage.Form form = new Foliage.Form(.35f, .7f, .05f, 8, .7f, .0004f, .05f);
        float x = p.metres / 2, y = 0, a = Bunch.UP - .12f, step = .47f / 24;
        for (int k = 0; k < 24; k++) {
            float s = k / 23f, length = .19f * (float) Math.pow(Math.sin(Math.PI * (.10 + .87 * s)), .75);
            Strokes.blade(p, x, y, a, step * 1.15f, .008f * (1 - .7f * s), 0, .05f, .05f, 0, 0, 0, 0x6A5A30, 0x6A5A30);
            x += step * Bunch.cos(a);
            y += step * Bunch.sin(a);
            a += .24f / 24;
            for (int side = -1; side <= 1 && k > 2; side += 2) {
                Foliage.leaf(p, x, y, a + side * (1.35f - .55f * s), length, .026f * (1 - .35f * s), side * -.08f, form, .03f + .001f * (k % 2),
                        p.vary(Painting.mix(0x2A5428, 0x5A8234, s), .10f, .03f), 0x86A058);
            }
        }
    }

    /** A shoot of a young tree with broad fresh leaves. */
    private static void saplingTwig(Painting p) {
        Foliage.Form form = new Foliage.Form(.6f, .7f, .12f, 8, .5f, .0010f, .03f);
        Bunch.stem(p, 9, .27f, .006f, 0x7A6242, 1.25f, .2f, (on, x, y, heading, z, s) -> {
            float length = on.range(.135f, .165f) * (1 - .25f * s);
            Foliage.stalked(on, x, y, heading, .018f, length, length * .52f, form, z, on.vary(Painting.mix(0x3E6E2A, 0x7CA244, s), .08f, .03f), 0xC4D888);
        });
    }

    // ---- The wood ----------------------------------------------------------

    static final List<Accent> ALL = List.of(
            Accent.of("Mossy log",                     Sort.DEADWOOD, Damp.WET, Warmth.ANY,  5.0,  .8, Deadwood::mossyLog,       LIGHT_CANOPY, DENSE_JUNGLE, SWAMP_FOREST, CLOUD_FOREST),
            Accent.of("Hollow log",                    Sort.DEADWOOD, Damp.ANY, Warmth.ANY,  3.6,  .9, Deadwood::hollowLog,      LIGHT_CANOPY, DENSE_JUNGLE, SWAMP_FOREST, CLEARING),
            Accent.of("Fallen branch",                 Sort.DEADWOOD, Damp.ANY, Warmth.ANY,  3.4,  .9, Deadwood::fallenBranch,   LIGHT_CANOPY, DENSE_JUNGLE, CLEARING, CLOUD_FOREST, GRASSLAND),
            Accent.of("Fallen bough with dead leaves", Sort.DEADWOOD, Damp.DRY, Warmth.ANY,  3.2, 1.0, Deadwood::witheredBough,  LIGHT_CANOPY, DENSE_JUNGLE, CLEARING, SWAMP_FOREST),
            Accent.of("Rotten stump",                  Sort.DEADWOOD, Damp.WET, Warmth.ANY,  1.6,  .8, Deadwood::rottenStump,    LIGHT_CANOPY, DENSE_JUNGLE, SWAMP_FOREST, CLOUD_FOREST, CLEARING),
            Accent.of("Dry snag",                      Sort.DEADWOOD, Damp.DRY, Warmth.ANY,  1.5, 3.2, Deadwood::drySnag,        CLEARING, GRASSLAND, DRY_SCRUB, LIGHT_CANOPY),
            Accent.of("Driftwood log",                 Sort.DEADWOOD, Damp.ANY, Warmth.ANY,  3.2,  .6, Deadwood::driftwoodLog,   SAND, ROCKY_BEACH, COAST_GRASS).only(Accent.Place.STRAND),
            Accent.of("Driftwood roots",               Sort.DEADWOOD, Damp.ANY, Warmth.ANY,  2.2, 1.3, Deadwood::driftwoodRoots, SAND, ROCKY_BEACH).only(Accent.Place.STRAND),
            Accent.of("Uprooted roots",                Sort.DEADWOOD, Damp.WET, Warmth.ANY,  3.0, 2.2, Deadwood::uprootedRoots,  DENSE_JUNGLE, LIGHT_CANOPY, SWAMP_FOREST),
            Accent.of("Bleached log",                  Sort.DEADWOOD, Damp.DRY, Warmth.HOT,  3.6,  .7, Deadwood::bleachedLog,    DRY_SCRUB, GRASSLAND, COAST_GRASS).sand(Accent.OnSand.ANYWHERE),
            Accent.of("Nurse log",                     Sort.DEADWOOD, Damp.WET, Warmth.COOL, 4.4, 1.2, Deadwood::nurseLog,       CLOUD_FOREST, DENSE_JUNGLE),
            Accent.of("Stick pile",                    Sort.DEADWOOD, Damp.DRY, Warmth.ANY,  1.8,  .4, Deadwood::stickPile,      DRY_SCRUB, LIGHT_CANOPY, GRASSLAND, CLEARING).sand(Accent.OnSand.ANYWHERE));

    /** A trunk that has lain for years, overgrown, with shelves of fungus: long and straight, broken in two, or thick and half sunk. */
    private static void mossyLog(Maker m) {
        m.light(.55, .4);
        Skin   bark  = Skin.of(Bark.CEDAR).colour(0x74706A).mossy(.95), end = Skin.grain(0x7A5A3C).mossy(.3);
        double turn  = m.range(-.3, .3);
        V      way   = V.towards(turn, .02);
        if (m.variant == 0) {
            var log = m.limb(way.times(-2.55).plus(V.UP, .24), way, 5.1, .31, .21, .05, 0);
            m.log(log, bark, end, 14, .14, .5);
            stubs(m, log, 6, .25, .8, .07, bark);
            shelves(m, log, 8, .1, .9);
        } else if (m.variant == 1) {
            V   from  = way.times(-2.45).plus(V.UP, .24), beyond = V.towards(turn + .22, -.03);
            var foot  = m.limb(from, V.towards(turn, .03), 2.55, .34, .30, .08, 0);
            var crown = m.limb(foot.point(1).plus(way, .62).plus(V.UP, -.10).plus(way.cross(V.UP), .16), beyond, 1.85, .28, .20, .10, 0);
            m.log(foot, bark, end, 14, .16, .8);
            m.log(crown, bark, end, 12, .16, .8);
            Skin torn = Skin.of(Bark.STRINGY).colour(0xA8846A);
            splinters(m, foot.point(1), foot.direction(1), .26, 11, .42, torn);
            splinters(m, crown.point(0), crown.direction(0).times(-1), .22, 9, .34, torn);
            stubs(m, foot, 2, .2, .7, .07, bark);
            stubs(m, crown, 3, .3, .8, .06, bark);
            shelves(m, foot, 6, .1, .85);
        } else {
            var log = m.limb(way.times(-1.9).plus(V.UP, .22), way, 3.8, .52, .44, .12, 0);
            m.log(log, bark.mossy(1), end.mossy(.7), 16, .20, .7);
            stubs(m, log, 3, .2, .8, .065, bark);
            shelves(m, log, 9, .1, .9);
            for (int k = 0; k < 4; k++) {
                V at = log.point(m.range(.05, .95)).plus(V.towards(turn + (k % 2 == 0 ? 1 : -1) * Math.PI / 2, 0), .48);
                m.mat(Skin.moss(m.vary(0x4F6E2A, .1, .03)), new V(at.x(), 0, at.z()), m.range(.24, .42), .09, .3, 5, 20);
            }
        }
    }

    /** Short, thick and open from end to end, dark inside, its rims in rags. */
    private static void hollowLog(Maker m) {
        m.light(.6, .35);
        double thick = new double[] {.44, .50, .38}[m.variant], half = new double[] {1.50, 1.20, 1.65}[m.variant], turn = new double[] {.75, 2.25, -.65}[m.variant];
        V      way   = V.towards(turn, .02);
        Skin   bark  = Skin.of(Bark.CEDAR).colour(0x86786C).mossy(new double[] {.45, .75, .25}[m.variant]);
        var    log   = m.limb(way.times(-half).plus(V.UP, thick * .82), way, 2 * half, thick, thick * .88, .10, 0);
        m.hollow(log, bark, Skin.of(Bark.STRINGY).colour(0xA08468), Skin.of(Bark.STRINGY).colour(0x3A2C24), 18, .16, .9, .17);
        Skin torn = Skin.of(Bark.STRINGY).colour(0x967660);
        for (int side = 0; side < 2; side++) {
            V out = log.direction(side).times(side == 0 ? -1 : 1);
            for (int k = 0; k < 6; k++) {
                V round = V.towards(m.angle(), m.range(-.2, 1.2)).square(out);
                m.wood(grown(m, log.point(side).plus(round, thick * .84).plus(out, -.15), out, m.range(.25, .45), .045, .006, 3, .15, 0), torn, 4);
            }
        }
        stubs(m, log, 2 + m.variant, .3, .75, .06, bark);
        shelves(m, log, 5, .15, .85);
        if (m.variant == 1) {
            V beside = log.point(.75).plus(way.cross(V.UP), -thick * 1.05);
            fern(m, new V(beside.x(), .02, beside.z()), .55, 9);
        }
    }

    /** A forked limb that rests on its own twigs, with bark on its thick end only. */
    private static void fallenBranch(Maker m) {
        m.light(.75, .2);
        m.round(new V(0, -.6, 0), 0, 1);
        bough(m, .075, 4 + m.variant, false);
    }

    /** As {@link #fallenBranch}, but fallen of late: brown leaves on all its twigs and some on the ground. */
    private static void witheredBough(Maker m) {
        m.light(.60, .4);
        m.round(new V(0, -.4, 0), 0, 1);
        for (int k = 0; k < 5; k++) m.flat(Skin.of(LITTER).colour(m.vary(0x808080, .1, .04)), new V(m.range(-.3, 1.2), .012 + .004 * k, m.range(-.55, .55)), m.angle(), m.range(.7, 1.0));
        bough(m, .060, 5 + m.variant, true);
    }

    /** A main limb along x, broken off at its foot, with branches at both sides of which some prop it up. */
    private static void bough(Maker m, double thick, int branches, boolean leaves) {
        Skin bark = Skin.of(Bark.CEDAR).colour(0x7C6C60).mossy(leaves ? 0 : .25), bare = leaves ? bark : Skin.of(Bark.BUTTRESS).colour(0x8C8070).bleached(.45);
        var  main = under(grown(m, new V(-1.6, thick * .8, m.range(-.2, .2)), V.towards(m.range(-.12, .12), .20), 2.7, thick, thick * .3, 10, .45, -.1), .40);
        m.log(main, bare, Skin.grain(0xA88860), 8, .08, 1.2);
        if (!leaves) m.log(part(main, 0, m.range(.35, .6), .012), bark, bark, 10, .12, 2.2);
        for (int k = 0; k < branches; k++) {
            double t = .22 + .74 * (k + m.range(.2, .7)) / branches, side = k % 2 == 0 ? 1 : -1;
            V      ahead = main.direction(t), across = ahead.cross(V.UP).unit().times(side);
            V      way   = ahead.times(m.range(.5, 1)).plus(across, m.range(.6, 1)).plus(V.UP, k % 3 == 2 ? m.range(.55, .9) : m.range(-.35, .15));
            var    limb  = under(grown(m, main.point(t), way, m.range(.9, 1.35) * (1.15 - .5 * t), main.radius(t) * .72, .010, 6, .55, k % 3 == 2 ? 0 : -.3), .95);
            m.wood(limb, k % 2 == 0 && !leaves ? bark : bare, 6);
            twigs(m, limb, 5, bare, leaves);
        }
        twigs(m, main, 4, bare, leaves);
    }

    /** Twigs along the outer part of a limb, each with a picture at its end. */
    private static void twigs(Maker m, Limb limb, int count, Skin wood, boolean leaves) {
        for (int k = 0; k <= count; k++) {
            boolean last = k == count;
            double  t = last ? 1 : .35 + .6 * k / count;
            V       dir = limb.direction(t), way = last ? dir : dir.plus(m.anyWay().square(dir), m.range(.6, 1.1)).plus(V.UP, .1).unit();
            var     twig = grown(m, limb.point(t), way, m.range(.20, .42), Math.max(.007, limb.radius(t) * .55), .005, 3, .4, 0);
            m.wood(twig, wood, 4);
            V       to = twig.direction(1);
            if (leaves) {
                for (int j = 0; j < 3; j++) {
                    double size = m.range(.34, .48);
                    m.frond(Skin.of(WITHERED).colour(m.vary(0x746F6C, .16, .05)), twig.point(.4 + .3 * j).plus(V.UP, .015), raised(m.astray(to, .8)), m.anyWay().plus(V.UP, .8), size, size, m.range(.1, .7), .10, 2);
                }
            } else {
                double size = m.range(.36, .52);
                m.frond(Skin.of(TWIGS).colour(m.vary(0x6E6860, .12, .03)), twig.point(.8), raised(to), m.anyWay().plus(V.UP, .6), size, size, m.range(-.2, .4), .08, 2);
            }
        }
    }

    /** The same way, but not down into the ground. */
    private static V raised(V way) { return new V(way.x(), Math.max(way.y(), .02), way.z()).unit(); }

    /** Roots that flare out, a torn top that has caved in, moss, shelves of fungus and a young plant inside. */
    private static void rottenStump(Maker m) {
        m.light(.55, .35);
        int      around = 30, roots = 5 + m.variant, seed = m.count(0, 1 << 20);
        double   begin = m.angle(), thick = m.range(.36, .44), high = new double[] {.52, .40, .64}[m.variant], gap = m.angle();
        double[] top = new double[around];
        for (int i = 0; i < around; i++) {
            double a = Maker.TURN * i / around;
            // lower at one side, where it fell
            top[i] = high * (1 + new double[] {.18, .42, .34}[m.variant] * Math.cos(a - gap) + .30 * Noise.fbm(i / (float) around, .3f, 5, 3, 2, .5f, seed) + .22 * (Noise.unit(i, 0, seed) - .5));
        }
        Skin bark = Skin.of(Bark.CEDAR).colour(0x786A5E).mossy(.85);
        shell(m, V.UP, top, .16, .24, 7, 0, bark, Skin.of(Bark.STRINGY).colour(0x6C5A4E).bleached(.12).mossy(.45), (a, y) ->
                thick * (1 - .10 * y + .07 * Math.cos(roots * (a - begin)) + .55 * Math.exp(-7 * Math.max(0, y)) * (.55 + .45 * Math.cos(roots * (a - begin)))));
        for (int k = 0; k < roots; k++) root(m, begin + Maker.TURN * k / roots + m.range(-.12, .12), thick * .8, m.range(.38, .55), .13, bark);
        for (int k = 0; k < 9; k++) {
            double a = begin + m.range(.6, 1.4) + 2.6 * (k % 2) + m.range(-.3, .3), y = m.range(.10, .8) * high * .8;
            V      out = V.towards(a, 0);
            m.shelf(out.times(thick * .93).plus(V.UP, y), out, m.range(.07, .15), .035, Skin.plain(m.pick(0xC07A3C, 0xD2A468, 0xA8683A)), Skin.plain(0xEADCBC));
        }
        m.lump(Skin.moss(0x55762A), new V(0, .13, 0), new V(thick * .7, .10, thick * .7), .2, 3, 0, 10);
        V inside = new V(.04, .22, .02);
        if (m.variant == 1) sapling(m, inside, .55); else fern(m, inside, .38, 9);
        for (int k = 0; k < 3; k++) {
            V at = V.towards(m.angle(), 0).times(m.range(.55, .68));
            m.mat(Skin.moss(m.vary(0x4F6E2A, .1, .03)), at, m.range(.14, .24), .06, .35, 4, 20);
        }
    }

    /** A dead trunk that still stands, grey, broken and split at its top, with a few stubs of limbs. */
    private static void drySnag(Maker m) {
        m.light(.75, .3);
        int        around = 22, seed = m.count(0, 1 << 20);
        double     thick = new double[] {.23, .27, .19}[m.variant], cleft = new double[] {1.9, 1.5, 2.1}[m.variant], begin = m.angle();
        // height and width of each spike, and where round the trunk it stands
        double[][] spikes = new double[][][] {{{3.15, 1.5, 0}, {2.65, 1.3, 2.9}}, {{2.75, 1.3, 0}, {1.9, 1.4, 2.4}}, {{3.5, 1.2, 0}, {2.9, 1.1, 2.1}, {2.45, 1, 4.1}}}[m.variant];
        double[]   top = new double[around];
        for (int i = 0; i < around; i++) {
            top[i] = cleft * (1 + .12 * (Noise.unit(i, 1, seed) - .5));
            for (double[] spike : spikes) {
                double off = Math.abs(Math.IEEEremainder(Maker.TURN * i / around - begin - spike[2], Maker.TURN)) / spike[1];
                top[i] = Math.max(top[i], cleft + (spike[0] - cleft) * (1 - Math.pow(off, .8)) + .10 * (Noise.unit(i, 2, seed) - .5));
            }
        }
        V    lean = V.towards(m.angle(), Math.PI / 2 - m.range(.03, .13));
        Skin wood = Skin.of(Bark.STRINGY).colour(0x8A8680).bleached(.78);
        shell(m, lean, top, cleft - .35, .3, 12, .22, wood, Skin.of(Bark.STRINGY).colour(0x8C7C6C).bleached(.45), (a, y) ->
                thick * (1 - .13 * y + .06 * Math.cos(3 * a + seed) + .6 * Math.exp(-6 * Math.max(0, y)) * (.6 + .4 * Math.cos(5 * a))));
        for (int k = 0; k < 5; k++) root(m, Maker.TURN * k / 5 + m.range(-.2, .2), thick * .9, m.range(.18, .32), .075, wood);
        for (int k = 0; k < 4 + m.variant; k++) {
            double y = cleft * (.38 + .55 * k / (3 + m.variant)), a = begin + Maker.GOLDEN * k;
            V      out = V.towards(a, m.range(.3, .8));
            var    stub = grown(m, lean.times(y / lean.y()).plus(out, thick * .4), out, m.range(.35, .75), .055, .028, 5, .4, .3);
            m.log(stub, wood, Skin.grain(0xB09878), 6, .1, 1.6);
            if (k % 2 == 0) m.wood(grown(m, stub.point(.6), m.astray(stub.direction(.6), .9), m.range(.2, .35), .022, .006, 3, .4, .2), wood, 4);
        }
    }

    /** Washed smooth and silver grey, thinner to one end, both ends round, a little sunk in. */
    private static void driftwoodLog(Maker m) {
        m.light(.80, .15);
        double turn = m.range(-.35, .35), thick = new double[] {.24, .19, .28}[m.variant], length = new double[] {3.2, 3.4, 2.5}[m.variant];
        V      way  = V.towards(turn, m.variant == 1 ? .05 : .01);
        Skin   wood = Skin.of(Bark.STRINGY).colour(new int[] {0x868A8E, 0x8C8B88, 0x7E8286}[m.variant]).bleached(.92);
        var    log  = worn(grown(m, way.times(-length / 2).plus(V.UP, thick * .55), way, length, thick, thick * .42, 14, new double[] {.18, .5, .15}[m.variant], 0));
        m.log(log, wood, wood, 14, .13, 0);
        for (int k = 0; k < 5; k++) crack(m, log, m.range(.12, .5), m.range(.15, .35), m.range(-1.4, 1.4), .008);
        for (int k = 0; k < new int[] {2, 2, 1}[m.variant]; k++) {
            double t = m.range(.3, .8);
            V      dir = log.direction(t), side = V.towards(m.angle(), m.range(.2, 1.1)).square(dir);
            m.wood(worn(grown(m, log.point(t), side.plus(dir, .7), m.range(.28, .6), log.radius(t) * .5, log.radius(t) * .28, 5, .3, 0)), wood, 8);
        }
        if (m.variant == 1) m.wood(worn(grown(m, log.point(.55), way.plus(way.cross(V.UP), .6).plus(V.UP, .2), 1.3, .11, .045, 8, .5, 0)), wood, 10);
    }

    /** The foot of a tree washed bare: a short piece of trunk that splits into winding pale roots, forked and thin at their ends. */
    private static void driftwoodRoots(Maker m) {
        m.light(.70, .35);
        Skin   wood = Skin.of(Bark.STRINGY).colour(new int[] {0x96928A, 0x868A8E, 0x9C9486}[m.variant]).bleached(.92);
        double turn = new double[] {.5, 2.3, -.3}[m.variant] + m.range(-.2, .2);
        V      axis = V.towards(turn, m.range(.05, .2)), across = axis.cross(V.UP).unit(), knot = new V(0, .31, 0).plus(axis, -.15);
        m.log(worn(grown(m, knot.plus(axis, .10), axis.times(-1).plus(V.UP, -.18), new double[] {.60, .35, .85}[m.variant], .21, .15, 6, .2, 0)), wood, wood, 12, .16, 0);
        int arms = 12 + m.variant;
        for (int k = 0; k < arms; k++) {
            double a = Maker.TURN * (k + m.range(-.35, .35)) / arms, length = m.range(.95, 1.55);
            V      out = V.UP.times(Math.sin(a)).plus(across, Math.cos(a));
            if (out.y() < 0) length *= .75;
            var    arm = pointed(grown(m, knot.plus(out, .07), out.plus(axis, m.range(.05, 1.0)), length, m.range(.09, .15), .010, 9, 1.7, m.range(-.5, .2)));
            m.wood(arm, wood, 8);
            for (int j = 0; j < 2; j++) {
                double t = m.range(.25, .7);
                V      side = m.anyWay().square(arm.direction(t));
                m.wood(pointed(grown(m, arm.point(t), arm.direction(t).plus(side, m.range(.6, 1.3)), length * m.range(.25, .55), arm.radius(t) * .8, .006, 5, 1.3, 0)), wood, 4);
            }
        }
    }

    /** With its thickness lost early on, as roots do. */
    private static Limb pointed(Limb limb) {
        double[] radius = limb.radius().clone();
        double   thin = radius[radius.length - 1];
        for (int i = 0; i < radius.length; i++) radius[i] = thin + (radius[0] - thin) * Math.pow(1 - i / (radius.length - 1.0), 1.7);
        return new Limb(limb.at(), radius);
    }
    /** The foot of a trunk that a storm threw over, its plate of roots on edge with the earth still in it. */
    private static void uprootedRoots(Maker m) {
        m.light(.50, .5);
        double turn = new double[] {.6, 2.4, -.5}[m.variant] + m.range(-.2, .2), wide = new double[] {.95, .80, 1.02}[m.variant], thick = new double[] {.30, .24, .34}[m.variant];
        V      way  = V.towards(turn, 0), across = way.cross(V.UP), middle = way.times(-1.0).plus(V.UP, wide * .92);
        Skin   bark = Skin.of(Bark.CEDAR).colour(0x7A6C60).mossy(.7), root = Skin.of(Bark.STRINGY).colour(0x7E7064).bleached(.15);
        var    log  = grown(m, middle.plus(V.UP, -.1), way.plus(V.UP, -.28), 2.2, thick, thick * .8, 9, .08, .1);
        m.log(log, bark, Skin.grain(0x8E6A48), 14, .14, 1.0);
        stubs(m, log, 2, .5, .85, .07, bark);
        earth(m, middle, way.times(-1), wide);
        for (int k = 0; k < 17; k++) {
            double a = Maker.TURN * (k + m.range(-.3, .3)) / 17, from = m.range(.1, .5) * wide;
            V      out = V.UP.times(Math.sin(a)).plus(across, Math.cos(a)), foot = middle.plus(out, from).plus(way, -.20);
            if (foot.y() < .1) continue;
            var    arm = grown(m, foot, out.plus(way, m.range(-.45, .05)), (wide - from) * m.range(1.1, 1.6), m.range(.045, .10), .008, 7, .8, 0);
            m.wood(arm, root, 6);
            V      to = arm.direction(1);
            for (int j = 0; j < 2; j++) {
                double size = m.range(.30, .48);
                m.frond(Skin.of(TWIGS).colour(0x6A5040), arm.point(.55 + .35 * j), raised(m.astray(to, .6)), way.times(-1), size, size * .8, m.range(-.3, .5), .08, 2);
            }
        }
        for (int k = 0; k < 3; k++) {
            double a = Math.PI * (.25 + .25 * k) + m.range(-.2, .2);
            fern(m, middle.plus(V.UP.times(Math.sin(a)).plus(across, Math.cos(a)), wide * .88).plus(way, .05), m.range(.28, .42), 6);
        }
        // crumbs that have fallen out
        m.mat(Skin.plain(0x4A3626).rough(.6), way.times(-1.1).plus(across, .1), wide * .62, .12, .6, 6, 24);
    }

    /** A round plate of dark earth with an uneven face and edge, standing on the ground. */
    private static void earth(Maker m, V middle, V facing, double wide) {
        int   around = 26, rows = 6, seed = m.count(0, 1 << 20);
        V     across = facing.cross(V.UP).unit();
        for (int face = -1; face <= 1; face += 2) {
            V[][] at = new V[rows][around];
            for (int j = 0; j < rows; j++) {
                for (int i = 0; i < around; i++) {
                    float  turn = i / (float) around, s = 1 - j / (rows - 1f);
                    double edge = wide * (1 + .40 * Noise.fbm(turn, .4f, 5, 3, 3, .65f, seed)), a = Maker.TURN * turn;
                    double deep = (face > 0 ? .24 : .15) * Math.sqrt(1 - s * s) + .30 * s * (1 - s) * 2 * Noise.fbm(turn, .5f * s, 5, 6, 2, .5f, seed + face);
                    V      p    = middle.plus(across, edge * s * Math.cos(a)).plus(V.UP, edge * s * Math.sin(a)).plus(facing, face * deep);
                    at[j][i] = new V(p.x(), Math.max(-.05, p.y()), p.z());
                }
            }
            m.sheet(at, middle.plus(facing, -4 * face), Skin.plain(face > 0 ? 0x4C3725 : 0x54422F).rough(.6));
        }
    }

    /** Pale and dry, without bark, with long splits, its ends in splinters. */
    private static void bleachedLog(Maker m) {
        m.light(.80, .2);
        double turn = m.range(-.35, .35), thick = new double[] {.23, .28, .20}[m.variant], length = new double[] {3.4, 2.7, 3.7}[m.variant];
        V      way  = V.towards(turn, .03);
        Skin   wood = Skin.of(Bark.STRINGY).colour(0xA09078).bleached(.8), raw = Skin.of(Bark.STRINGY).colour(0xB49A78).bleached(.5);
        var    log  = grown(m, way.times(-length / 2).plus(V.UP, thick * .8), way, length, thick, thick * .68, 10, .15, 0);
        m.log(log, wood, Skin.grain(0xB89C74), 14, .10, 1.2);
        splinters(m, log.point(0), log.direction(0).times(-1), thick * .85, 7, .38, raw);
        splinters(m, log.point(1), log.direction(1), thick * .6, 7, .45, raw);
        stubs(m, log, 4 + m.variant, .15, .9, thick * .28, wood);
        for (int k = 0; k < 9; k++) crack(m, log, m.range(.02, .55), m.range(.18, .42), m.range(-1.3, 1.3), .016);
    }

    /** A dark split along a log, {@code round} radians from its top and half {@code wide} metres across. */
    private static void crack(Maker m, Limb log, double from, double share, double round, double wide) {
        int      n = 6;
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double t   = from + share * i / n;
            V      dir = log.direction(t), top = V.UP.square(dir);
            at[i]     = log.point(t).plus(top.times(Math.cos(round)).plus(dir.cross(top), Math.sin(round)), log.radius(t) * .99);
            radius[i] = .002 + wide * Math.sin(Math.PI * i / n);
            round    += m.range(-.07, .07);
        }
        m.wood(new Limb(at, radius), Skin.plain(0x3A2E24), 4);
    }

    /** An old trunk under a thick coat of moss, with ferns and a row of little trees that have taken root on it. */
    private static void nurseLog(Maker m) {
        m.light(.60, .35);
        double turn = m.range(-.25, .25), thick = new double[] {.34, .40, .30}[m.variant], length = new double[] {4.3, 3.6, 4.6}[m.variant];
        int    green = new int[] {0x527A2C, 0x5F842E, 0x486E32}[m.variant];
        V      way = V.towards(turn, .01), side = way.cross(V.UP);
        var    log = grown(m, way.times(-length / 2).plus(V.UP, thick * .72), way, length, thick, thick * .8, 12, .14, 0);
        m.log(log, Skin.moss(green), Skin.grain(0x6A4E34).mossy(.7), 14, .24, .6);
        for (int k = 0; k < 8; k++) {
            double t = m.range(.03, .97), size = m.range(.14, .26), a = m.range(-1.2, 1.2);
            V      at = log.point(t).plus(V.UP.times(Math.cos(a)).plus(side, Math.sin(a)), log.radius(t) * .75);
            m.lump(Skin.moss(m.vary(green, .14, .05)), at, new V(size * 1.2, size * .75, size), .2, 3, -.2, 10);
        }
        for (int k = 0; k < 5; k++) {
            V at = log.point((k + m.range(.2, .8)) / 5).plus(side, (k % 2 == 0 ? 1 : -1) * thick * m.range(.55, .95));
            m.mat(Skin.moss(m.vary(green, .10, .03)), new V(at.x(), 0, at.z()), m.range(.30, .52), .14, .3, 5, 18);
        }
        int plants = 7;
        for (int k = 0; k < plants; k++) {
            double t = .06 + .88 * (k + m.range(.25, .75)) / plants;
            V      at = log.point(t).plus(V.UP, log.radius(t) * .95).plus(side, m.range(-.10, .10));
            if ((k + m.variant) % 2 == 0) fern(m, at, m.range(.42, .60), 9); else sapling(m, at, m.range(.40, .85));
        }
    }

    /** Broken sticks thrown over each other, thick ones and thin ones. */
    private static void stickPile(Maker m) {
        m.light(.60, .2);
        int sticks = 26 + 5 * m.variant;
        for (int k = 0; k < sticks; k++) {
            double share = (k + .5) / sticks, thick = m.range(.012, .036) * (1.2 - .5 * share), length = m.range(.6, 1.25), a = m.angle();
            // one end down, the other on those below, which are higher towards the middle
            V      middle = V.towards(m.angle(), 0).times(.38 * Math.sqrt(m.range(0, 1))).plus(V.UP, thick + .24 * share), way = V.towards(a, m.range(-.22, .22) * (.3 + share));
            Skin   bark = Skin.of(m.chance(.5) ? Bark.CEDAR : Bark.STRINGY).colour(m.vary(m.pick(0x8A7460, 0x7A6452, 0x988878), .12, .04)).bleached(m.range(0, .65));
            var    stick = grown(m, middle.plus(way, -length / 2), way, length, thick, thick * .55, 4, .3, 0);
            m.log(stick, bark, Skin.grain(0xB8986A), 6, 0, 1.2);
            if (k % 3 == 0) m.wood(grown(m, stick.point(.55), m.astray(stick.direction(.5), .9), m.range(.2, .4), thick * .5, .005, 3, .4, 0), bark, 4);
        }
        for (int k = 0; k < 14; k++) {
            double a = m.angle(), size = m.range(.35, .55);
            m.frond(Skin.of(TWIGS).colour(m.vary(0x8A7C70, .15, .03)), V.towards(a, 0).times(m.range(0, .45)).plus(V.UP, m.range(.02, .22)), V.towards(a + m.range(-1, 1), m.range(0, .25)), V.UP, size, size, .15, .06, 2);
        }
    }

    // ---- What they share ---------------------------------------------------

    /** As {@link Maker#limb}, but of so many pieces, and it comes to rest on the ground by its underside. */
    private static Limb grown(Maker m, V from, V way, double length, double thick, double thin, int pieces, double crooked, double up) {
        V[]      at = new V[pieces + 1];
        double[] radius = new double[pieces + 1];
        V        now = from, drift = m.anyWay();
        way = way.unit();
        for (int i = 0; i <= pieces; i++) {
            radius[i] = thick + (thin - thick) * i / pieces;
            at[i]     = now = new V(now.x(), Math.max(now.y(), radius[i] * .5), now.z());
            now   = now.plus(way, length / pieces);
            drift = drift.times(.55).plus(m.anyWay(), .8);
            way   = way.plus(drift, crooked / Math.sqrt(pieces)).plus(V.UP, up / pieces).unit();
        }
        return new Limb(at, radius);
    }

    /** The piece of a limb between two shares of its length, thicker by so many metres. */
    private static Limb part(Limb limb, double from, double to, double thicker) {
        int      n = 5;
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = from + (to - from) * i / n;
            at[i]     = limb.point(t);
            radius[i] = limb.radius(t) + thicker;
        }
        return new Limb(at, radius);
    }

    /** Bent over, the more the higher it is, so that it stays below a height. */
    private static Limb under(Limb limb, double high) {
        V[] at = new V[limb.at().length];
        for (int i = 0; i < at.length; i++) {
            V p = limb.at()[i];
            at[i] = new V(p.x(), high * (1 - Math.exp(-p.y() / high)), p.z());
        }
        return new Limb(at, limb.radius());
    }

    /** With both ends worn round. */
    private static Limb worn(Limb limb) {
        int      n = limb.at().length, more = 3;
        V[]      at = new V[n + 2 * more];
        double[] radius = new double[at.length];
        System.arraycopy(limb.at(), 0, at, more, n);
        System.arraycopy(limb.radius(), 0, radius, more, n);
        for (int k = 1; k <= more; k++) {
            double far = Math.sin(Math.PI / 2 * k / more), left = Math.max(.02, Math.cos(Math.PI / 2 * k / more)), a = limb.radius()[0], b = limb.radius()[n - 1];
            at[more - k]             = limb.at()[0].plus(limb.direction(0), -a * far);
            radius[more - k]         = a * left;
            at[more + n - 1 + k]     = limb.at()[n - 1].plus(limb.direction(1), b * far);
            radius[more + n - 1 + k] = b * left;
        }
        return new Limb(at, radius);
    }

    /** What is left of branches that broke off, anywhere but on the underside. */
    private static void stubs(Maker m, Limb log, int count, double from, double to, double thick, Skin bark) {
        for (int k = 0; k < count; k++) {
            double t = from + (to - from) * (k + m.range(.1, .9)) / count;
            V      dir = log.direction(t), side = V.towards(m.angle(), m.range(.2, 1.2)).square(dir);
            var    stub = m.limb(log.point(t).plus(side, log.radius(t) * .6), side.plus(dir, m.range(.3, 1.2)), m.range(2.5, 8) * thick, thick * m.range(.8, 1.1), thick * .65, .3, .1);
            m.log(stub, bark, Skin.grain(0x8A6C48), 8, .15, .8);
        }
    }

    /** Fungus in shelves on both sides of a log. */
    private static void shelves(Maker m, Limb log, int count, double from, double to) {
        for (int k = 0; k < count; k++) {
            double t = m.range(from, to);
            V      out = log.direction(t).cross(V.UP).unit().times(m.chance(.5) ? 1 : -1);
            m.shelf(log.point(t).plus(out, log.radius(t) * .88).plus(V.UP, m.range(-.05, .16)), out, m.range(.07, .15), .035, Skin.plain(m.pick(0xB5763C, 0xC89A5E, 0x9C5F34)), Skin.plain(0xE4D6B4));
        }
    }

    /** Long points of torn wood that stand out of a broken end. */
    private static void splinters(Maker m, V end, V out, double radius, int count, double length, Skin wood) {
        for (int k = 0; k < count; k++) {
            V round = m.anyWay().square(out);
            m.wood(grown(m, end.plus(round, radius * m.range(.25, .95)).plus(out, -.12), m.astray(out, .22), length * m.range(.6, 1.3), radius * m.range(.12, .24), .003, 3, .15, 0), wood, 4);
        }
    }

    /** A root that runs out from the foot of a trunk and down into the ground. */
    private static void root(Maker m, double azimuth, double from, double length, double thick, Skin bark) {
        int      n = 5;
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double s = i / (double) n;
            at[i]     = V.towards(azimuth, 0).times(from + length * s).plus(V.UP, thick * (1.1 * (1 - s) * (1 - s) - .55 * s));
            radius[i] = thick * (1 - .55 * s);
            azimuth  += m.range(-.16, .16);
        }
        m.wood(new Limb(at, radius), bark, 8);
    }

    /** Metres from the axis of a trunk to its outside, for an angle round it and a height. */
    private interface Outline { double at(double angle, double y); }

    /**
     * A broken trunk that stands on the ground, open at its top.
     *
     * @param lean  the way it grows
     * @param top   its height at so many places round it
     * @param floor how high up it is hollow down to
     * @param wall  of its radius, how thick its rim is
     * @param rows  of quads from the ground to its top
     * @param twist radians that its grain turns to a metre
     */
    private static void shell(Maker m, V lean, double[] top, double floor, double wall, int rows, double twist, Skin outside, Skin inside, Outline outline) {
        int   around = top.length, down = 5;
        V[][] out = new V[rows + 1][around], in = new V[down + 1][around];
        V     along = lean.times(1 / lean.y());
        for (int i = 0; i < around; i++) {
            double a = Maker.TURN * i / around;
            for (int j = 0; j <= rows; j++) {
                double y = -.06 + (top[i] + .06) * Math.pow(j / (double) rows, 1.4);
                out[j][i] = along.times(y).plus(V.towards(a + twist * y, 0), outline.at(a, y));
            }
            in[0][i] = out[rows][i];
            double low = Math.min(floor, top[i] - .06);
            for (int j = 1; j <= down; j++) {
                double s = (j - 1) / (down - 1.0), y = top[i] - .015 + (low - top[i]) * Math.pow(s, .7);
                in[j][i] = along.times(y).plus(V.towards(a + twist * y, 0), outline.at(a, top[i]) * (1 - wall) * (1 - Math.pow(s, 2.5)));
            }
        }
        m.sheet(out, new V(0, -.6, 0), outside);
        m.sheet(in, new V(0, -20, 0), inside);
    }

    /** A small fern that grows on wood. */
    private static void fern(Maker m, V at, double size, int fronds) {
        m.round(at.plus(V.UP, -.5), 0, 1);
        m.rosette(Skin.of(FERN).colour(m.vary(0x808080, .10, .04)), at, size, .62, fronds, 1.25, .35, 1.1);
    }

    /** A young tree, a foot or two high. */
    private static void sapling(Maker m, V at, double high) {
        m.round(at.plus(V.UP, -.2), 0, 1);
        var    stem = grown(m, at, m.astray(V.UP, .2), high * .75, .013, .006, 4, .2, .2);
        double begin = m.angle();
        m.wood(stem, Skin.of(Bark.CEDAR), 4);
        for (int k = 0; k < 7; k++) {
            double t = .35 + .65 * k / 6, size = high * m.range(.50, .62) * (1.1 - .35 * t);
            m.frond(Skin.of(SAPLING).colour(m.vary(0x808080, .10, .04)), stem.point(t), V.towards(begin + Maker.GOLDEN * k, .15 + 1.0 * t * t), V.UP, size, size, .6, .06, 3);
        }
    }

    private Deadwood() { }
}
