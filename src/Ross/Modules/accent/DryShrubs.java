package Ross.Modules.accent;

import Ross.Modules.accent.Accent.Damp;
import Ross.Modules.accent.Accent.Sort;
import Ross.Modules.accent.Accent.Warmth;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.Foliage;
import Ross.Modules.tree.Limb;
import Ross.Modules.tree.V;

import java.util.ArrayList;
import java.util.List;

import static Ross.Modules.world.terrain.region.Biome.*;

/** Shrubs of the coast and of dry land: grey, thorny, sparse or half dead. */
final class DryShrubs {

    // ---- Pictures ----------------------------------------------------------

    private static final Picture SAGE     = new Picture("sage",             2, .30f, DryShrubs::sageTwig);
    private static final Picture CREOSOTE = new Picture("creosote-twig",    1, .34f, DryShrubs::creosoteTwig);
    /** Yellow green as it is, and grey green for the rabbitbrush. */
    private static final Picture NARROW   = new Picture("greasewood-twig",  1, .30f, DryShrubs::narrowLeaves);
    /** Dull gold as it is, and violet for the heather. */
    private static final Picture HEADS    = new Picture("rabbitbrush-head", 1, .26f, DryShrubs::flowerHeads);
    private static final Picture OVALS    = new Picture("saltbush-twig",    1, .40f, DryShrubs::ovalLeaves);
    private static final Picture FEATHERS = new Picture("acacia-twig",      1, .40f, DryShrubs::acaciaTwig);
    private static final Picture TWIGS    = new Picture("dry-twigs",        1, .40f, DryShrubs::dryTwigs);
    private static final Picture SCALES   = new Picture("heather-shoots",   1, .28f, DryShrubs::heatherShoots);

    static final List<Picture> PICTURES = List.of(SAGE, CREOSOTE, NARROW, HEADS, OVALS, FEATHERS, TWIGS, SCALES);

    /** A twig with small narrow leaves of grey green. */
    private static void sageTwig(Painting p) {
        Foliage.Form form = new Foliage.Form(.7f, .4f, 0, 3, .4f, .0002f, .02f);
        for (int k = 0; k < 3; k++) {
            float bend = (k - 1) * .75f;
            Bunch.stem(p, 17, .25f - .03f * Math.abs(k - 1), .005f, 0x8C7C66, 1.0f, bend, (on, x, y, heading, z, s) -> {
                for (int j = 0; j < 2; j++) {
                    float length = on.range(.030f, .046f);
                    Foliage.leaf(on, x, y, heading + on.range(-.6f, .6f), length, length * .26f, 0, form, z + .003f * j,
                            on.vary(Painting.mix(0x5C6A4E, 0x8C9A74, s), .12f, .04f), 0xA2AC8C);
                }
            });
        }
    }

    /** Thin dark twigs with pairs of tiny olive leaves towards their ends. */
    private static void creosoteTwig(Painting p) {
        Foliage.Form form = new Foliage.Form(.6f, .6f, 0, 2, .4f, .0002f, 0);
        forked(p, p.metres / 2, 0, Bunch.UP, .29f, .0042f, 2, .03f, 0x4E4234, (on, x, y, heading, z, s) -> {
            if (s < .3f) return;
            for (int side = -1; side <= 1; side += 2) {
                float length = on.range(.016f, .024f);
                Foliage.leaf(on, x, y, heading + side * on.range(.4f, .9f), length, length * .46f, side * .08f, form, z + .006f,
                        on.vary(Painting.mix(0x474E26, 0x737A3C, s), .14f, .04f), 0x8E9254);
            }
        });
    }

    /** Stiff pale stems, thick with leaves like short needles that point forward. */
    private static void narrowLeaves(Painting p) {
        Foliage.Form form = new Foliage.Form(.35f, .45f, 0, 1, .4f, .0002f, 0);
        fan(p, 6, .52f, 17, .27f, .0042f, 0xC8BC9A, .8f, (on, x, y, heading, z, s) -> {
            for (int j = 0; j < 2; j++) {
                float length = on.range(.030f, .046f);
                Foliage.leaf(on, x, y, heading + on.range(-.35f, .35f), length, length * .16f, on.range(-.08f, .08f), form, z + .003f * j,
                        on.vary(Painting.mix(0x65783A, 0x9AAA54, s), .13f, .04f), 0xB6C07C);
            }
        });
    }

    /** Fine stems that all end about as high, each in a tuft of small florets. */
    private static void flowerHeads(Painting p) {
        for (int k = 0; k < 17; k++) {
            float t = (k + .5f) / 17 * 2 - 1, a = Bunch.UP + t * .62f + p.range(-.04f, .04f), reach = p.range(.105f, .205f), z = .02f + .002f * (k * 7 % 17);
            Strokes.blade(p, p.metres / 2, 0, a, reach, .0030f, t * -.3f, z, z, .004f, 0, .2f, 0x7E8A64, 0x9AA272);
            float x = p.metres / 2 + reach * Bunch.cos(a), y = reach * Bunch.sin(a);
            for (int j = 0; j < 22; j++) {
                float fx = x + p.range(-.021f, .021f), fy = y + p.range(-.026f, .014f), heading = Bunch.UP + p.range(-1.2f, 1.2f);
                Strokes.blade(p, fx, fy, heading, p.range(.010f, .018f), .0042f, 0, z + .01f, z + .02f + .001f * j, 0, 0, .3f,
                        p.vary(0x8A7638, .12f, .03f), p.vary(p.chance(.2) ? 0xC8B878 : 0xB09A48, .12f, .03f));
            }
        }
    }

    /** Blunt oval leaves with a pale bloom on them. */
    private static void ovalLeaves(Painting p) {
        Foliage.Form form = new Foliage.Form(.55f, .45f, 0, 3, .4f, .0003f, .05f);
        fan(p, 6, .56f, 15, .335f, .005f, 0xA89C84, 1.1f, (on, x, y, heading, z, s) -> {
            for (int j = 0; j < 2; j++) {
                float length = on.range(.030f, .046f);
                Foliage.leaf(on, x, y, heading + on.range(-.5f, .5f), length, length * .58f, on.range(-.08f, .08f), form, z + .004f * j,
                        on.vary(Painting.mix(0x5F6C50, 0x8F9C7A, s), .12f, .035f), 0xA4AD8E);
            }
        });
    }

    /** A zigzag twig with finely feathered leaves and long white thorns in pairs. */
    private static void acaciaTwig(Painting p) {
        Foliage.Form form = new Foliage.Form(.5f, .5f, 0, 1, .4f, 0, 0);
        Bunch.stem(p, 9, .28f, .0055f, 0x6E5A44, 1.15f, .25f, (on, x, y, heading, z, s) -> {
            for (int side = -1; side <= 1; side += 2) {
                Strokes.blade(on, x, y, heading + side * .75f, on.range(.026f, .040f), .0026f, 0, z, z + .012f, 0, 0, .9f, 0xC8BEA4, 0xE8E2D0);
            }
            for (int j = -1; j <= 1; j++) {
                Foliage.feather(on, x, y, heading + j * .62f, on.range(.085f, .115f) * (1 - .25f * s), on.range(-.3f, .3f), 12, .019f, .34f, form,
                        z + .008f * (1 - Math.abs(j)), 0x465434, 0x6E7D4A);
            }
        });
    }

    /** Dry twigs that fork again and again, without a leaf. */
    private static void dryTwigs(Painting p) {
        for (int k = -1; k <= 1; k++) {
            forked(p, p.metres / 2, 0, Bunch.UP + .5f * k, .33f - .05f * Math.abs(k), .0074f, 2, .03f + .01f * k, 0xA0968A, null);
        }
    }

    /** Short shoots clothed in scales, all over a disc. */
    private static void heatherShoots(Painting p) {
        Foliage.Form form = new Foliage.Form(.5f, .7f, 0, 1, .4f, 0, 0);
        Bunch.round(p, 230, .040f, (on, x, y, heading, z, s) -> {
            int green = on.vary(Painting.mix(0x56643E, 0x929E70, s), .14f, .04f);
            for (int j = 0; j < 8; j++) {
                float t = j / 7f, ax = x + .031f * t * Bunch.cos(heading), ay = y + .031f * t * Bunch.sin(heading);
                for (int side = -1; side <= 1; side += 2) {
                    Foliage.leaf(on, ax, ay, heading + side * .5f * (1 - .7f * t), .0105f, .0044f, 0, form, z + .002f * j,
                            Foliage.shade(green, .85f + .35f * t), 0xB4B98E);
                }
            }
        });
    }

    /**
     * Straight stems that spread from the middle of the lower edge, with leaves by turns at both sides.
     *
     * @param spread radians between the outer stems and the middle one
     * @param reach  metres that the middle one is long
     * @param wide   radians between the lowest leaves and their stem; those higher up are closer to it
     */
    private static void fan(Painting p, int stems, float spread, int leaves, float reach, float thick, int colour, float wide, Bunch.Leaf leaf) {
        for (int k = 0; k < stems; k++) {
            float t = 2f * k / (stems - 1) - 1, a = Bunch.UP + t * spread, step = reach * (1 - .14f * t * t) / leaves, x = p.metres / 2, y = 0;
            for (int j = 0; j <= leaves; j++) {
                float s = j / (float) leaves, z = .03f + .004f * j + .0005f * k;
                if (j > 1) leaf.lay(p, x, y, a + (j == leaves ? 0 : (j % 2 == 0 ? 1 : -1) * wide * (1 - .55f * s)) + p.range(-.12f, .12f), z, s);
                Foliage.twig(p, x, y, a, step * 1.15f, thick * (1 - .6f * s), colour, z - .002f);
                x += step * Bunch.cos(a);
                y += step * Bunch.sin(a);
                a += p.range(-.05f, .05f);
            }
        }
    }

    /**
     * A twig that forks, painted.
     *
     * @param levels how many times its twigs fork
     * @param leaf   lays what is on the outer twigs, or null for none
     */
    private static void forked(Painting p, float x, float y, float a, float length, float width, int levels, float z, int colour, Bunch.Leaf leaf) {
        int   steps = 4 + levels, side = p.chance(.5) ? 1 : -1;
        float step = length / steps;
        for (int k = 0; k < steps; k++) {
            float s = (k + 1f) / steps;
            Strokes.blade(p, x, y, a, step * 1.1f, width * (1 - .5f * s), 0, z, z, 0, 0, 0, p.vary(colour, .08f, .02f), colour);
            x += step * Bunch.cos(a);
            y += step * Bunch.sin(a);
            a += p.range(-.20f, .20f);
            if (leaf != null && levels < 2) leaf.lay(p, x, y, a, z, s);
            if (levels > 0 && k < steps - 1) {
                forked(p, x, y, a + side * p.range(.45f, .85f), length * p.range(.42f, .60f) * (1 - .35f * s), width * .62f, levels - 1, z - .002f, colour, leaf);
                side = -side;
            }
        }
    }

    // ---- The shrubs --------------------------------------------------------

    static final List<Accent> ALL = List.of(
            Accent.of("Sagebrush",             Sort.DRY, Damp.DRY, Warmth.ANY,  1.5, 1.0, DryShrubs::sagebrush,    DRY_SCRUB, COAST_GRASS, GRASSLAND),
            Accent.of("Creosote bush",         Sort.DRY, Damp.DRY, Warmth.HOT,  1.9, 1.5, DryShrubs::creosote,     DRY_SCRUB, GRASSLAND),
            Accent.of("Rabbitbrush",           Sort.DRY, Damp.DRY, Warmth.MILD, 1.4,  .9, DryShrubs::rabbitbrush,  DRY_SCRUB, GRASSLAND, COAST_GRASS),
            Accent.of("Saltbush",              Sort.DRY, Damp.ANY, Warmth.HOT,  1.7,  .9, DryShrubs::saltbush,     SAND, COAST_GRASS, DRY_SCRUB, ROCKY_BEACH).sand(Accent.OnSand.ANYWHERE),
            Accent.of("Thorn acacia",          Sort.DRY, Damp.DRY, Warmth.HOT,  2.4, 1.8, DryShrubs::acacia,       DRY_SCRUB, GRASSLAND),
            Accent.of("Tumbleweed",            Sort.DRY, Damp.DRY, Warmth.HOT,  1.0,  .8, DryShrubs::tumbleweed,   DRY_SCRUB, COAST_GRASS, SAND).sand(Accent.OnSand.ANYWHERE),
            Accent.of("Dead shrub",            Sort.DRY, Damp.DRY, Warmth.ANY,  1.5, 1.1, DryShrubs::deadShrub,    DRY_SCRUB, COAST_GRASS, GRASSLAND, ROCKY_BEACH).sand(Accent.OnSand.ANYWHERE),
            Accent.of("Agave",                 Sort.DRY, Damp.ANY, Warmth.HOT,  1.4,  .9, DryShrubs::agave,        DRY_SCRUB, ROCKY_BEACH, COAST_GRASS),
            Accent.of("Prickly pear",          Sort.DRY, Damp.DRY, Warmth.HOT,  1.6, 1.0, DryShrubs::pricklyPear,  DRY_SCRUB, ROCKY_BEACH),
            Accent.of("Beach heather",         Sort.DRY, Damp.ANY, Warmth.COOL, 1.3,  .4, DryShrubs::beachHeather, SAND, COAST_GRASS, CLOUD_FOREST).sand(Accent.OnSand.ANYWHERE),
            Accent.of("Greasewood after rain", Sort.DRY, Damp.WET, Warmth.HOT,  1.7, 1.1, DryShrubs::greasewood,   DRY_SCRUB, COAST_GRASS, GRASSLAND));

    /** Crooked grey stems that spread from the ground, and a loose head of grey green twigs. */
    private static void sagebrush(Maker m) {
        double size = new double[] {1, .86, 1.08}[m.variant];
        m.light(.6, .4);
        m.round(new V(0, -.1, 0), .95, .45);
        Skin wood = Skin.of(Bark.STRINGY).bleached(.7).colour(0x908C86);
        var  tips = grow(m, new Maker.Growth(6 + m.variant, .46 * size, .95, .022, 4, 2, .52, .65, .8, .7), wood, 4, 2, 1);
        for (Maker.Tip tip : tips) {
            for (int k = 0; k < 3; k++) {
                V way = m.astray(tip.way().plus(V.UP, .6), .7);
                m.frond(Skin.of(SAGE).colour(m.vary(0x808080, .12, .04)), tip.at().plus(way, -.06), way, m.anyWay(), m.range(.24, .34), .26, m.range(-.2, .4), .1, 2);
            }
        }
    }

    /** Many thin dark stems that fan out like flowers in a vase, with a little olive only at their ends. */
    private static void creosote(Maker m) {
        double size = new double[] {1, .84, 1.06}[m.variant];
        m.light(.7, .3);
        m.round(new V(0, .2, 0), 0, 1);
        Skin wood = Skin.of(Bark.STRINGY).bleached(.35).colour(0x605850);
        var  tips = grow(m, new Maker.Growth(12 + 2 * m.variant, .92 * size, .74, .012, 3, 2, .44, .40, .35, .12), wood, 4, 2, 1);
        for (Maker.Tip tip : tips) {
            if (tip.at().y() < .55 * size) continue;
            V way = m.astray(tip.way().plus(V.UP, .2), .5);
            m.frond(Skin.of(CREOSOTE).colour(m.vary(0x808080, .12, .05)), tip.at().plus(way, -.06), way, m.anyWay(), m.range(.20, .32), .27, m.range(-.2, .3), .12, 2);
        }
    }

    /** A dense round broom of fine grey green stems, all of them ending in dull gold. */
    private static void rabbitbrush(Maker m) {
        double size = new double[] {1, .85, 1.1}[m.variant];
        V      radii = new V(.62 * size, .74 * size, .56 * size), foot = new V(0, 0, 0);
        m.light(.6, .4);
        m.round(foot, .75 * size, .45);
        head(m, Skin.of(NARROW).colour(0x82829A), foot, radii.times(.62), .36 * size, 190, 1.0, .05, 1);
        head(m, Skin.of(NARROW).colour(0x86849C), foot, radii.times(.88), .36 * size, 330, 1.0, .02, 1);
        head(m, Skin.of(NARROW).colour(0x86849C), foot, radii.times(.98), .30 * size, 120, 1.0, .02, 2);
        head(m, Skin.of(HEADS), foot, radii, .27 * size, 110 + 30 * m.variant, 1.1, .30, 2);
        tufts(m, Skin.of(HEADS), foot, radii.times(1.02), .19 * size, 90 + 25 * m.variant, .40);
    }

    /** Rounded and full of small pale leaves down to the ground. */
    private static void saltbush(Maker m) {
        int    domes = 2 + m.variant;
        double begin = m.angle();
        for (int k = 0; k < domes; k++) {
            double a = begin + Maker.TURN * k / domes + m.range(-.3, .3), off = m.range(.26, .36), size = k == 0 ? 1 : m.range(.66, .86);
            V      radii = new V(.60 * size, .82 * size, .57 * size), foot = new V(off * Math.cos(a), 0, off * Math.sin(a));
            int    count = (int) (510.0 / domes * Math.sqrt(size));
            m.light(.6, .35);
            m.round(foot, .8 * size, .4);
            m.lump(Skin.plain(0x626C54), foot, radii.times(.66), .25, 5, 0, 12);
            head(m, Skin.of(OVALS), foot, radii.times(.80), .36, count, .45, .02, 1);
            head(m, Skin.of(OVALS), foot, radii, .32, count, .45, .02, 2);
        }
    }

    /** Crooked stems that carry a flat roof of feathered leaves, with white thorns on all of its wood. */
    private static void acacia(Maker m) {
        double high = new double[] {1.50, 1.28, 1.58}[m.variant], wide = new double[] {.92, .84, .96}[m.variant], begin = m.angle();
        int    stems = 2 + m.variant, branches = 24 / stems;
        Skin   wood  = Skin.of(Bark.CEDAR).colour(0x8A8078).bleached(.35);
        m.light(.75, .3);
        m.round(new V(0, -.6, 0), 0, 1);
        for (int k = 0; k < stems; k++) {
            double a = begin + Maker.TURN * k / stems + m.range(-.3, .3), out = stems == 2 ? .30 * wide : .40 * wide;
            V      fork = new V(out * Math.cos(a), high * m.range(.34, .46), out * Math.sin(a));
            Limb   stem = crooked(m, V.towards(a, 0).times(.05).plus(V.UP, -.04), fork, .042, .026, .11, 8);
            m.wood(stem, wood, 6);
            for (int j = 0; j < branches; j++) {
                double b = Maker.GOLDEN * j + a, far = wide * .62 * Math.sqrt((j + .6) / branches), x = fork.x() * 1.12 + far * Math.cos(b), z = fork.z() * 1.12 + far * Math.sin(b);
                V      end = new V(x, high - .24 * (x * x + z * z) / (wide * wide) + m.range(-.12, .06), z);
                Limb   branch = crooked(m, stem.point(m.range(.6, 1)), end, .016, .006, .09, 4);
                m.wood(branch, wood, 4);
                for (double t = .2; t < .9; t += .25) spine(m, branch.point(t), m.anyWay(), .10, .0055, 0xDCD6C6);
                for (int i = 0; i < 19; i++) {
                    V way = V.towards(Maker.GOLDEN * i + j, m.range(-.25, .65)), foot = end.plus(way, m.range(-.05, .08)).plus(V.UP, m.range(-.14, .06));
                    m.frond(Skin.of(FEATHERS).colour(m.vary(0x808080, .15, .05)), foot, way, V.UP.plus(m.anyWay(), .6), m.range(.26, .38), .34, m.range(.1, .7), .08, 2);
                }
            }
        }
    }

    /** A dead ball of curved straw brown twigs, blown here and lying loose. */
    private static void tumbleweed(Maker m) {
        double size = new double[] {.45, .37, .49}[m.variant], begin = m.angle();
        V      middle = new V(0, size * .86, 0), foot = middle.plus(V.towards(m.angle(), m.range(-.3, .8)), -.55 * size);
        Skin   stem = Skin.of(Bark.STRINGY).bleached(.5).colour(0x988468);
        m.light(.7, .3);
        m.round(middle.plus(V.UP, -.2), size * 1.1, .5);
        // all of them start at the broken foot, off to one side, and close round the ball
        for (int k = 0; k < 84; k++) {
            V        out = V.towards(begin + Maker.GOLDEN * k, Math.asin(1 - 2 * (k + .5) / 84)), aside = m.anyWay().square(out);
            double   far = size * m.range(.70, 1.05);
            V[]      at = new V[6];
            double[] thick = new double[6];
            for (int i = 0; i < 6; i++) {
                double t = i / 5.0, turn = 1.2 * (t - .5);
                V      on = middle.plus(out.times(Math.cos(turn)).plus(aside, Math.sin(turn)), far);
                at[i]    = foot.plus(on.minus(foot), Math.pow(t, .6));
                at[i]    = new V(at[i].x(), Math.max(.01, at[i].y() * .94), at[i].z());
                thick[i] = .0075 - .0055 * t;
            }
            m.wood(new Limb(at, thick), stem, 4);
        }
        for (int k = 0; k < 150; k++) {
            V out = V.towards(begin + Maker.GOLDEN * k, Math.asin(1 - 2 * (k + .5) / 150)), way = m.anyWay().square(out).plus(out, m.range(0, .5));
            V at = middle.plus(out, size * m.range(.45, .92)).plus(way, -.12);
            m.frond(Skin.of(TWIGS).colour(m.vary(0x86765C, .18, .05)), at, way, out, m.range(.26, .38), .32, m.range(.6, 1.1), .12, 3);
        }
    }

    /** What is left of a shrub: grey wood that forks and forks, and no leaf. */
    private static void deadShrub(Maker m) {
        double size = new double[] {.98, .8, 1.03}[m.variant];
        m.light(.75, .3);
        m.round(new V(0, -.4, 0), 0, 1);
        Skin wood = Skin.of(Bark.STRINGY).bleached(.9).colour(0x868380);
        var  tips = grow(m, new Maker.Growth(7 + m.variant, .54 * size, .80, .019, 3, 3, .60, .56, .95, .55), wood, 5, 3, 1, 1);
        for (Maker.Tip tip : tips) {
            if (m.chance(.45)) continue;
            V way = m.astray(tip.way(), .5);
            m.frond(Skin.of(TWIGS).colour(m.vary(0x7A7876, .14, .03)), tip.at().plus(way, -.04), way, m.anyWay(), m.range(.18, .28), .24, m.range(-.3, .3), .1, 2);
        }
    }

    /** A rosette of thick stiff blue grey leaves, each a gutter that ends in a dark spine. The last has flowered and dies. */
    private static void agave(Maker m) {
        double size = new double[] {.95, .80, 1}[m.variant], begin = m.angle();
        int    leaves = 34 + 3 * m.variant;
        m.light(.6, .25);
        for (int k = 0; k < leaves; k++) {
            double in = 1 - (k + .5) / leaves, a = begin + Maker.GOLDEN * k, up = .20 + 1.32 * Math.pow(in, 1.05) + m.range(-.05, .05);
            double long1 = size * (.70 + .12 * in) * m.range(.92, 1.06);
            int    colour = m.vary(m.variant == 2 && in < .3 ? 0x94906C : 0x82938A, .08, .03);
            gutter(m, V.towards(a, 0).times(.05 * size).plus(V.UP, .10 * in), V.towards(a, up), long1, .155 * size, .042 * size, m.range(.10, .35) * (1 - .6 * in), colour);
        }
        if (m.variant != 2) return;
        Skin dry = Skin.plain(0x9A7E5C);
        Limb stalk = m.limb(new V(0, .1, 0), new V(.06, 1, .04), 2.05, .034, .010, .10, 0);
        m.wood(stalk, dry, 6);
        for (int k = 0; k < 13; k++) {
            double t = .58 + .41 * k / 12;
            Limb   arm = fewer(m.limb(stalk.point(t), V.towards(Maker.GOLDEN * k, .25), .34 * (1.15 - t) / .57 + .06, .010, .006, .2, .9), 3);
            m.wood(arm, dry, 4);
            for (int j = 0; j < 4; j++) {
                V way = m.astray(arm.direction(1).plus(V.UP, .5), .7);
                m.frond(Skin.of(HEADS).colour(0x605670), arm.point(1).plus(way, -.05), way, m.anyWay(), .15, .15, .1, .1, 2);
            }
        }
    }

    /** Flat green pads that grow from the rims of others, with spines, and fruit or flowers along the topmost. */
    private static void pricklyPear(Maker m) {
        double begin = m.angle();
        m.light(.7, .3);
        for (int k = 0; k < 5; k++) {
            double a = begin + Maker.GOLDEN * k, off = k == 0 ? 0 : m.range(.13, .25), up = k == 0 ? 1.45 : m.range(.75, 1.2);
            pads(m, V.towards(a, 0).times(off).plus(V.UP, -.03), V.towards(a, up), V.towards(a + m.range(-.9, .9), 0), m.range(.31, .38), 2);
        }
    }

    /** Low cushions of wiry scaly shoots that run into each other; all but the first have flowers. */
    private static void beachHeather(Maker m) {
        int    cushions = 4 + m.variant;
        double begin = m.angle();
        for (int k = 0; k < cushions; k++) {
            double a = begin + Maker.GOLDEN * k, off = k == 0 ? 0 : m.range(.28, .42), size = k == 0 ? 1.15 : m.range(.65, 1);
            V      radii = new V(.30 * size, .27 * size, .28 * size), middle = new V(off * Math.cos(a), .02, off * Math.sin(a));
            m.light(.7, .15);
            m.round(middle.plus(V.UP, -.15), .45 * size, .55);
            m.lump(Skin.plain(0x555E42), middle, radii.times(.70), .22, 5, 0, 10);
            m.crown(Skin.of(SCALES), middle, radii, .20, (int) (670.0 / cushions * size), .20, .02);
            if (m.variant == 0) continue;
            tufts(m, Skin.of(HEADS).colour(0x6A5CC8), middle, radii.times(1.05), .085, 20, .40);
        }
    }

    /** Full of fresh juicy leaves after rain, with the pale thorny ends of its stiff stems sticking out. */
    private static void greasewood(Maker m) {
        double size = new double[] {1.08, .92, 1.16}[m.variant];
        m.light(.8, .3);
        Skin wood = Skin.plain(0xBCB096);
        var  tips = grow(m, new Maker.Growth(9, .54 * size, 1.15, .014, 4, 2, .52, .8, .4, .45), wood, 3, 2, 1);
        for (Maker.Tip tip : tips) if (m.chance(.5)) spine(m, tip.at(), tip.way(), .30, .006, 0xE0D8C0);
        m.light(.6, .4);
        m.round(new V(0, 0, 0), .95 * size, .45);
        for (Maker.Tip tip : tips) {
            for (int k = 0; k < 4; k++) {
                V way = m.astray(tip.way().plus(V.UP, .4), .9);
                m.frond(Skin.of(NARROW).colour(m.vary(0x808080, .14, .05)), tip.at().plus(way, -.12), way, m.anyWay(), m.range(.22, .32), .28, 0, .12, 1);
            }
        }
    }

    // ---- Their parts -------------------------------------------------------

    /** As {@link Maker#shrub} from the origin, but with as many pieces along the wood of each level as are given, for thin twigs to cost little. */
    private static List<Maker.Tip> grow(Maker m, Maker.Growth g, Skin wood, int... pieces) {
        List<Maker.Tip> tips = new ArrayList<>();
        double          begin = m.angle();
        for (int i = 0; i < g.stems(); i++) {
            double lean = g.spread() * Math.sqrt((i + m.range(.2, .8)) / g.stems()), a = begin + Maker.GOLDEN * i;
            V      from = V.towards(a, 0).times(g.thick() * m.range(.5, 2.5)).plus(V.UP, -.02);
            branch(m, from, V.towards(a, Math.PI / 2 - lean), g.length() * m.range(.8, 1.15), g.thick() * m.range(.75, 1.1), g, 0, wood, pieces, tips);
        }
        return tips;
    }

    private static void branch(Maker m, V from, V way, double length, double thick, Maker.Growth g, int level, Skin wood, int[] pieces, List<Maker.Tip> tips) {
        boolean last = level == g.levels();
        Limb    limb = fewer(m.limb(from, way, length, thick, thick * (last ? .3 : .5), g.crooked(), g.up()), pieces[level]);
        m.wood(limb, wood, level == 0 && thick > .015 ? 6 : 4);
        tips.add(new Maker.Tip(limb.point(1), limb.direction(1)));
        if (last) return;
        double turn = m.angle();
        for (int k = 0; k < g.forks(); k++) {
            double t   = .35 + .6 * (k + m.range(.2, .8)) / g.forks(), off = g.wide() * m.range(.75, 1.25);
            V      dir = limb.direction(t), side = V.towards(turn + Maker.GOLDEN * k, 0).square(dir);
            branch(m, limb.point(t), dir.times(Math.cos(off)).plus(side, Math.sin(off)), length * g.shorter() * m.range(.8, 1.15), limb.radius(t) * .75,
                    g, level + 1, wood, pieces, tips);
        }
    }

    /** The same wood in so many pieces. */
    private static Limb fewer(Limb limb, int pieces) {
        V[]      at = new V[pieces + 1];
        double[] thick = new double[pieces + 1];
        for (int i = 0; i <= pieces; i++) {
            at[i]    = limb.point(i / (double) pieces);
            thick[i] = limb.radius(i / (double) pieces);
        }
        return new Limb(at, thick);
    }

    /** Wood from one point to another that strays from the straight line by up to {@code off} metres. */
    private static Limb crooked(Maker m, V from, V to, double thick, double thin, double off, int pieces) {
        V[]      at = new V[pieces + 1];
        double[] radius = new double[pieces + 1];
        V        one = m.anyWay(), two = m.anyWay();
        for (int i = 0; i <= pieces; i++) {
            double t = i / (double) pieces;
            at[i]     = from.plus(to.minus(from), t).plus(one, off * Math.sin(Math.PI * t)).plus(two, off * .7 * Math.sin(3 * Math.PI * t));
            radius[i] = thick + (thin - thick) * t;
        }
        return new Limb(at, radius);
    }

    /** A thorn. */
    private static void spine(Maker m, V at, V way, double length, double thick, int colour) {
        m.wood(new Limb(new V[] {at, at.plus(way.unit(), length)}, new double[] {thick, .0004}), Skin.plain(colour), 4);
    }

    /**
     * Shoots all over the round head of a shrub, looking up and out.
     *
     * @param foot    the middle of it, on the ground
     * @param upright how much more they grow upward than outward
     * @param lowest  from which height, as a share of the upper radius, there are any
     * @param steps   pieces along each
     */
    private static void head(Maker m, Skin picture, V foot, V radii, double size, int count, double upright, double lowest, int steps) {
        for (int k = 0; k < count; k++) {
            double y   = 1 - (1 - lowest) * (k + .5) / count, a = Maker.GOLDEN * k + m.range(-.3, .3), flat = Math.sqrt(1 - y * y), far = m.range(.84, 1.08) * (1 + lumps(a, y));
            V      out = new V(flat * Math.cos(a), y, flat * Math.sin(a)), way = m.astray(out.plus(V.UP, upright), .55);
            V      tip = foot.plus(new V(out.x() * radii.x(), out.y() * radii.y(), out.z() * radii.z()), far), from = tip.plus(way, -.8 * size);
            // those at the rim would reach far into the ground
            if (from.y() < -.10) from = new V(from.x(), -.10, from.z());
            m.frond(picture.colour(m.vary(picture.colour(), .12, .04)), from, way, out.plus(m.anyWay(), .7), size, size, steps == 1 ? 0 : m.range(-.1, .5), .12, steps);
        }
    }

    /** Small tufts laid on the round head of a shrub, face outward, which show from above too. */
    private static void tufts(Maker m, Skin picture, V foot, V radii, double size, int count, double lowest) {
        for (int k = 0; k < count; k++) {
            double y   = m.range(lowest, 1), a = m.angle(), flat = Math.sqrt(1 - y * y), far = m.range(.95, 1.05) * (1 + lumps(a, y));
            V      out = new V(flat * Math.cos(a), y, flat * Math.sin(a));
            m.dome(picture.colour(m.vary(picture.colour(), .12, .03)), foot.plus(new V(out.x() * radii.x(), out.y() * radii.y(), out.z() * radii.z()), far), m.astray(out, .6), size * m.range(.8, 1.2));
        }
    }

    /** How far the outside of a head comes and goes, as a share, so that it is no smooth ball. */
    private static double lumps(double around, double high) {
        return Math.sqrt(1 - high * high) * (.10 * Math.sin(3 * around + 5 * high) + .07 * Math.sin(5 * around - 7 * high)) + .05 * Math.sin(9 * high + 2 * around);
    }

    /**
     * A thick pointed leaf, hollowed above along its middle, with a spine at its tip.
     *
     * @param droop radians that it bends down along its length
     */
    private static void gutter(Maker m, V foot, V way, double length, double wide, double thick, double droop, int colour) {
        double[] share = {0, .12, .30, .50, .70, .87, 1}, width = {.62, .60, .84, 1, .80, .44, .07};
        V        side = way.cross(V.UP).unit(), at = foot;
        V[][]    rings = new V[share.length][8];
        for (int j = 0; j < share.length; j++) {
            double bent = droop * share[j];
            V      up   = side.cross(way), along = way.times(Math.cos(bent)).plus(up, -Math.sin(bent)), top = side.cross(along);
            if (j > 0) at = at.plus(along, length * (share[j] - share[j - 1]));
            double w = wide / 2 * width[j], t = thick * Math.min(1, 1.15 - share[j]) * Math.min(1, 2.5 * width[j]);
            double[] x = {-1, -.55, 0, .55, 1, .6, 0, -.6}, y = {.62, .30, .16, .30, .62, -.30, -.60, -.30};
            for (int i = 0; i < 8; i++) rings[j][i] = at.plus(side, w * x[i]).plus(top, t * y[i]);
            if (j == share.length - 1) spine(m, at.plus(along, -.01), along, .05, thick * .09, 0x3A2A24);
        }
        // in two halves, as normals are told apart by a point inside that has to see all of a piece
        for (int half = 0; half < 2; half++) {
            V[][] some = {rings[3 * half], rings[3 * half + 1], rings[3 * half + 2], rings[3 * half + 3]};
            V     inside = some[1][2].plus(some[1][6]).plus(some[2][2]).plus(some[2][6]).times(.25);
            m.sheet(some, inside, Skin.plain(colour).rough(.12));
        }
    }

    /**
     * A pad of a prickly pear, and those that grow from it.
     *
     * @param face  what its flat side looks towards, about
     * @param after how many more may stand on each other on it
     */
    private static void pads(Maker m, V foot, V way, V face, double length, int after) {
        way  = way.unit();
        face = face.square(way);
        V        side = way.cross(face), middle = foot.plus(way, length * .55);
        double   wide = length * m.range(.38, .44), thick = length * .085;
        double[] share = {0, .07, .26, .52, .77, .94, 1}, width = {.22, .42, .80, 1, .90, .52, .06};
        V[][]    rings = new V[share.length][8];
        for (int j = 0; j < share.length; j++) {
            for (int i = 0; i < 8; i++) {
                double a = Maker.TURN * i / 8;
                rings[j][i] = foot.plus(way, length * share[j]).plus(side, wide * width[j] * Math.cos(a)).plus(face, thick * Math.min(1, .35 + width[j]) * Math.min(1, 2.2 * width[j]) * Math.sin(a));
            }
        }
        m.sheet(rings, middle, Skin.plain(m.vary(after == 0 ? 0x84994E : after == 1 ? 0x718648 : 0x737B52, .08, .03)));
        for (int k = 0; k < 9; k++) {
            double x = .72 * Math.sqrt((k + .5) / 9) * Math.cos(Maker.GOLDEN * k), y = .72 * Math.sqrt((k + .5) / 9) * Math.sin(Maker.GOLDEN * k), near = Math.sqrt(1 - x * x - y * y);
            V      out = k % 2 == 0 ? face : face.times(-1);
            spine(m, middle.plus(side, wide * x).plus(way, length * .45 * y).plus(out, thick * near * .9), m.astray(out, .7), m.range(.030, .055), .0022, 0xE6DCC0);
        }
        double turn = m.range(-.25, .25);
        int    children = after == 0 ? 0 : after == 2 ? 2 : m.count(1, 2);
        for (int k = 0; k < children; k++) {
            double a   = turn + (k - (children - 1) / 2.0) * .85;
            V      out = way.times(Math.cos(a)).plus(side, Math.sin(a));
            V      rim = middle.plus(way, length * .43 * Math.cos(a)).plus(side, wide * .95 * Math.sin(a));
            pads(m, rim, out.plus(V.UP, .35).plus(m.anyWay(), .2), face.plus(side, m.range(-.9, .9)), length * m.range(.78, .95), after - 1);
        }
        if (children > 0 || m.chance(new double[] {.75, .35, .25}[m.variant])) return;
        for (int k = 0; k < 3; k++) {
            if (m.chance(.3)) continue;
            double a   = (k - 1) * .55 + turn;
            V      out = way.times(Math.cos(a)).plus(side, Math.sin(a)), rim = middle.plus(way, length * .43 * Math.cos(a)).plus(side, wide * .93 * Math.sin(a));
            if (m.variant == 1) {
                m.turned(Skin.plain(0xD8B838), rim, out, new double[] {.010, .016, .036, .020, 0}, new double[] {0, .026, .056, .044, .040}, 5);
            } else {
                m.turned(Skin.plain(m.vary(0x96283A, .15, .04)), rim, out, new double[] {.010, .021, .022, .014, 0}, new double[] {0, .020, .042, .058, .054}, 5);
            }
        }
    }

    private DryShrubs() { }
}
