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

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static Ross.Modules.world.terrain.region.Biome.*;

/** Bramble and other thick low growth that one would not walk through. */
final class Thickets {

    // ---- Pictures ----------------------------------------------------------

    private static final Picture BRAMBLE = new Picture("bramble",        1, .42f, Thickets::brambleLeaves);
    private static final Picture THORNS  = new Picture("thorn-twigs",    1, .42f, Thickets::thornTwigs);
    private static final Picture JUNIPER = new Picture("juniper-spray",  1, .34f, Thickets::juniperSpray);
    private static final Picture ROSE    = new Picture("rose-leaves",    1, .50f, Thickets::roseLeaves);
    private static final Picture GORSE   = new Picture("gorse-shoots",   1, .34f, Thickets::gorseShoots);
    private static final Picture HEARTS  = new Picture("vine-hearts",    1, .55f, Thickets::vineHearts);
    private static final Picture LANCES  = new Picture("marsh-lances",   1, .48f, Thickets::marshLances);
    private static final Picture NETTLE  = new Picture("nettle-tier",    1, .40f, Thickets::nettleTier);

    static final List<Picture> PICTURES = List.of(BRAMBLE, THORNS, JUNIPER, ROSE, GORSE, HEARTS, LANCES, NETTLE);

    /** A shoot with leaves of three and five leaflets, and some berries. */
    private static void brambleLeaves(Painting p) {
        Foliage.Form form = new Foliage.Form(.55f, .75f, .08f, 9, .5f, .0008f, .08f);
        Bunch.stem(p, 6, .30f, .005f, 0x7A4A38, 1.25f, .3f, (on, x, y, heading, z, s) -> {
            float stalk = .035f, fx = x + stalk * Bunch.cos(heading), fy = y + stalk * Bunch.sin(heading);
            Foliage.twig(on, x, y, heading, stalk, .003f, 0x8A6A44, z);
            int colour = on.vary(on.chance(.12) ? 0x8A4A2C : Painting.mix(0x2E5222, 0x5C8436, s), .12f, .04f), leaflets = s < .6f ? 5 : 3;
            for (int k = 0; k < leaflets; k++) {
                float t = k - (leaflets - 1) / 2f, length = (.075f - .010f * Math.abs(t)) * on.range(.9f, 1.1f);
                Foliage.leaf(on, fx, fy, heading + t * .75f, length, length * .62f, 0, form, z + .002f * (2 - Math.abs(t)), colour, 0xA9BE78);
            }
            if (on.chance(.35)) {
                for (int k = 0; k < 7; k++) {
                    float bx = x + on.range(-.012f, .012f), by = y + on.range(-.012f, .012f), top = z + .03f;
                    int   berry = on.vary(on.chance(.3) ? 0x9C2A38 : 0x241A30, .2f, .05f);
                    on.around(bx, by, .0075f, (i, dx, dy) -> on.put(i, top + (float) Math.sqrt(Math.max(0, .0075f * .0075f - dx * dx - dy * dy)), berry));
                }
            }
        });
    }

    /** Bare twigs that change their way at every thorn, with hardly a leaf. */
    private static void thornTwigs(Painting p) {
        for (int k = 0; k < 5; k++) {
            float t = k - 2;
            zigzag(p, p.metres / 2 + .012f * t, 0, Bunch.UP - .34f * t, .37f - .025f * Math.abs(t), .0080f, .03f + .010f * (k * 3 % 5), 2);
        }
    }

    private static void zigzag(Painting p, float x, float y, float heading, float length, float thick, float z, int forks) {
        Foliage.Form form = new Foliage.Form(.6f, .5f, 0, 3, .4f, .0002f, .02f);
        float step = .042f;
        int   steps = Math.round(length / step), colour = p.vary(0x82725F, .18f, .04f);
        for (int k = 0; k < steps; k++) {
            float side = k % 2 == 0 ? 1 : -1, a = heading + side * .38f, wide = thick * (1 - .6f * k / steps);
            Strokes.blade(p, x, y, a, step * 1.05f, wide, 0, z, z, 0, 0, 0, colour, colour);
            x += step * Bunch.cos(a);
            y += step * Bunch.sin(a);
            heading += p.range(-.14f, .14f);
            float out = heading + side * p.range(.9f, 1.4f);
            Strokes.blade(p, x, y, out, p.range(.030f, .046f), .0062f, 0, z, z + .006f, 0, 0, 1, colour, 0xBCB0A4);
            if (forks > 0 && k > 1 && p.chance(.34)) zigzag(p, x, y, heading + side * p.range(.5f, .8f), length * (1 - k / (float) steps) * .7f, wide * .8f, z + .004f, forks - 1);
            if (p.chance(.18)) {
                for (int j = 0; j < 3; j++) {
                    float leaf = p.range(.012f, .019f);
                    Foliage.leaf(p, x, y, out + p.range(-1.2f, 1.2f), leaf, leaf * .5f, 0, form, z + .008f, p.vary(0x7C8A48, .15f, .05f), 0xA8AE74);
                }
            }
        }
    }

    /** A flat fan of cords that are covered with scales. */
    private static void juniperSpray(Painting p) {
        float x = p.metres / 2, y = 0, step = .30f / 12;
        for (int k = 0; k <= 12; k++) {
            float s = k / 12f;
            for (int side = -1; side <= 1; side += 2) {
                float long1 = (.185f * (1 - s) + .035f) * Math.min(1, .45f + 2.6f * s) * p.range(.68f, 1.12f);
                float a = Bunch.UP + side * (.88f - .20f * s) + p.range(-.13f, .13f), bx = x, by = y, piece = long1 / 6;
                if (k > 0) cord(p, x, y, a, long1, .045f + .002f * (k % 3), s);
                for (int j = 1; j < 6 && k > 0; j++) {
                    bx += piece * Bunch.cos(a);
                    by += piece * Bunch.sin(a);
                    cord(p, bx, by, a + (j % 2 == 0 ? 1 : -1) * p.range(.55f, .8f), .050f * (1 - .1f * j) * p.range(.7f, 1.15f), .04f + .002f * j, s);
                }
            }
            Foliage.twig(p, x, y, Bunch.UP, step * 1.1f, .006f * (1 - .6f * s), 0x7A6A48, .046f);
            y += step;
        }
        cord(p, x, y - step, Bunch.UP, .032f, .05f, 1);
    }

    /** One shoot of scales that lie over each other, paler towards its tip. */
    private static void cord(Painting p, float x, float y, float heading, float length, float z, float young) {
        int scales = Math.max(3, Math.round(length / .0042f)), colour = p.vary(Painting.mix(0x33584C, 0x4E7C6C, young), .14f, .04f);
        for (int k = 0; k < scales; k++) {
            float s = k / (float) scales, along = length * s, fx = x + along * Bunch.cos(heading), fy = y + along * Bunch.sin(heading);
            int   scale = Painting.mix(Foliage.shade(colour, .8f), Painting.mix(colour, 0xA4C4B4, .40f), s);
            for (int side = -1; side <= 1; side += 2) {
                Strokes.blade(p, fx, fy, heading + side * .5f, .0095f * (1.1f - .4f * s), .0046f, 0, z, z + .003f, 0, 0, .9f, scale, Painting.mix(scale, 0xC4D8C8, .3f));
            }
        }
    }

    /** A round bunch of leaves of seven wrinkled leaflets. */
    private static void roseLeaves(Painting p) {
        Bunch.round(p, 46, .15f, (on, x, y, heading, z, s) -> {
            int   colour = on.vary(Painting.mix(0x2A4A26, 0x527A36, s), .14f, .04f);
            float step = .031f, a = heading;
            Foliage.twig(on, x, y, a, step * 3.6f, .0035f, 0x9AA060, z + .001f);
            for (int k = 1; k <= 4; k++) {
                float fx = x + step * (k - .2f) * Bunch.cos(a), fy = y + step * (k - .2f) * Bunch.sin(a);
                for (int side = -1; side <= 1; side += 2) {
                    float length = .046f * (.85f + .06f * k) * on.range(.92f, 1.08f);
                    if (k < 4) toothed(on, fx, fy, a + side * 1.05f, length, length * .62f, .55f, .55f, 9, .10f, 6, .0010f, z + .002f, on.vary(colour, .06f, .02f), 0xA8BC78);
                }
                if (k == 4) toothed(on, fx, fy, a, .052f, .033f, .55f, .55f, 9, .10f, 6, .0010f, z + .003f, colour, 0xA8BC78);
            }
        });
    }

    /** Shoots with spines instead of leaves, all round and close. */
    private static void gorseShoots(Painting p) {
        float x = p.metres / 2;
        spines(p, x, 0, Bunch.UP, .325f, .10f);
        for (int k = 0; k < 12; k++) {
            float s = k / 12f, side = k % 2 == 0 ? 1 : -1;
            spines(p, x, .012f + .21f * s, Bunch.UP + side * (.95f - .35f * s) + p.range(-.1f, .1f), .19f * (1 - .45f * s) * p.range(.85f, 1.1f), .05f + .003f * k);
        }
    }

    private static void spines(Painting p, float x, float y, float heading, float length, float z) {
        int   count = Math.round(length / .0032f), bark = p.vary(0x5C6A36, .1f, .03f);
        float bend = p.range(-.3f, .3f), step = length / count;
        for (int k = 0; k < count; k++) {
            float s = k / (float) count, long1 = p.range(.024f, .036f) * (1 - .45f * s);
            int   colour = p.vary(Painting.mix(0x2C4A26, 0x4C7030, s), .16f, .04f);
            Foliage.twig(p, x, y, heading, step * 1.3f, .005f * (1 - .5f * s), bark, z);
            Strokes.blade(p, x, y, heading + (k % 2 == 0 ? 1 : -1) * p.range(.25f, 1.15f), long1, .0044f, p.range(-.3f, .3f), z, z + .012f, 0, 0, 1, colour,
                    Painting.mix(colour, 0x9CA860, .45f));
            x += step * Bunch.cos(heading);
            y += step * Bunch.sin(heading);
            heading += bend / count;
        }
    }

    /** A runner with leaves like hearts on long stalks. */
    private static void vineHearts(Painting p) {
        Bunch.stem(p, 9, .41f, .006f, 0x7C8A44, 1.35f, .25f, (on, x, y, heading, z, s) -> {
            float stalk = on.range(.045f, .085f), length = .165f * (1.05f - .45f * s) * on.range(.9f, 1.1f), a = heading + on.range(-.3f, .3f);
            Foliage.twig(on, x, y, heading, stalk, .0035f, 0x8E9A54, z);
            heart(on, x + stalk * Bunch.cos(heading), y + stalk * Bunch.sin(heading), a, length, z + .004f, on.vary(Painting.mix(0x2C5A24, 0x6A9C3A, s), .12f, .04f), 0xAFC878);
        });
    }

    /** An upright shoot, red, with long narrow leaves. */
    private static void marshLances(Painting p) {
        Foliage.Form form = new Foliage.Form(.65f, .8f, .06f, 14, .9f, .0003f, .02f);
        Bunch.stem(p, 17, .34f, .0075f, 0xA04A3C, .85f, .16f, (on, x, y, heading, z, s) -> {
            float length = .195f * (1 - .38f * s) * on.range(.85f, 1.1f);
            Foliage.leaf(on, x, y, heading, length, length * .155f, on.range(-.14f, .14f), form, z,
                    on.vary(on.chance(.07) ? 0xA08A3C : Painting.mix(0x2C4C28, 0x587C3C, s), .13f, .04f), 0xB4BE80);
        });
    }

    /** What stands round a stem at one height, seen from above: two pairs of toothed leaves crosswise, and thin flowers between. */
    private static void nettleTier(Painting p) {
        float m = p.metres / 2;
        for (int k = 0; k < 4; k++) {
            boolean upper = k % 2 == 1;
            float   a = k * Bunch.UP + p.range(-.10f, .10f), stalk = .028f, length = (upper ? .150f : .165f) * p.range(.95f, 1.04f), z = upper ? .06f : .04f;
            Foliage.twig(p, m, m, a, stalk * 1.1f, .005f, 0x8A9A50, z);
            toothed(p, m + stalk * Bunch.cos(a), m + stalk * Bunch.sin(a), a, length, length * .56f, .42f, .95f, 13, .20f, 7, .0014f, z,
                    p.vary(upper ? 0x4E7C34 : 0x3E6A2C, .06f, .03f), 0x9EB868);
            for (int j = 0; j < 3; j++) {
                float b = a + Bunch.UP / 2 + p.range(-.3f, .3f);
                for (int i = 0; i < 9; i++) {
                    float far = .012f + .008f * i;
                    Strokes.blade(p, m + far * Bunch.cos(b), m + far * Bunch.sin(b), b + p.range(-1, 1), .010f, .0035f, 0, .035f, .036f, 0, 0, .3f, 0x94A060, 0xA8AE78);
                }
            }
        }
        for (int k = 0; k < 4; k++) {
            float a = (k + .5f) * Bunch.UP + p.range(-.2f, .2f);
            toothed(p, m, m, a, .058f, .030f, .5f, .9f, 8, .18f, 5, .0008f, .08f, p.vary(0x74A048, .08f, .03f), 0xB4C87C);
        }
    }

    /**
     * A leaf with an edge like a saw.
     *
     * @param foot  how fast it widens, as in {@link Foliage.Form}, and {@code head} how fast it narrows
     * @param teeth on each side, {@code deep} as a share of its width there
     * @param pairs of side ribs, {@code quilt} metres that it bulges between them
     */
    private static void toothed(Painting p, float x, float y, float heading, float length, float width, float foot, float head, int teeth, float deep,
                                int pairs, float quilt, float z, int colour, int vein) {
        float ex = Bunch.cos(heading), ey = Bunch.sin(heading), widest = foot / (foot + head), half = width / 2, light = p.range(-.05f, .05f);
        p.around(x + ex * length / 2, y + ey * length / 2, .5f * length + half, (i, dx, dy) -> {
            float px = dx + ex * length / 2, py = dy + ey * length / 2, s = (px * ex + py * ey) / length, t = py * ex - px * ey;
            if (s <= 0 || s >= 1) return;
            float tooth = teeth * s, wide = half * (float) (Math.pow(s / widest, foot) * Math.pow((1 - s) / (1 - widest), head));
            wide *= 1 - deep * (tooth - Noise.floor(tooth));
            float r = Math.abs(t);
            if (r >= wide) return;
            float rim  = r / wide, along = pairs * (s - .55f * r / length) + (t > 0 ? .5f : 0), off = Math.abs(along - Noise.floor(along) - .5f) * 2;
            float bulge = 1 - off * off * off, middle = Noise.smooth(.016f * length, .005f * length, r);
            int   c = Foliage.shade(colour, (1 + light * Math.signum(t)) * (.88f + .26f * bulge * (.4f + .6f * rim)));
            c = Painting.mix(c, vein, .30f * Noise.smooth(.82f, 1, off));
            c = Painting.mix(c, vein, .75f * middle);
            p.put(i, z + quilt * bulge + .05f * length * s * (1 - s) + .08f * r, c);
        });
    }

    /** How far it is from the notch to the edge of a leaf like a heart, from its tip round to the notch again. */
    private static final float[] HEART = {.92f, .78f, .69f, .64f, .60f, .575f, .56f, .55f, .54f, .53f, .515f, .49f, .45f, .39f, .30f, .17f, .02f};

    /** A leaf like a heart, whose stalk ends in the notch between its lobes and whose ribs all begin there. */
    private static void heart(Painting p, float x, float y, float heading, float length, float z, int colour, int vein) {
        float light = p.range(-.06f, .06f);
        p.around(x, y, length, (i, dx, dy) -> {
            float r = (float) Math.sqrt(dx * dx + dy * dy) / length, a = (float) Math.atan2(dy, dx) - heading;
            a -= 2 * (float) Math.PI * Noise.floor(a / (2 * (float) Math.PI) + .5f);
            float side = Math.signum(a), turn = Math.abs(a);
            float at = Math.min(HEART.length - 1.001f, turn / (float) Math.PI * (HEART.length - 1)), edge = HEART[(int) at] + (HEART[(int) at + 1] - HEART[(int) at]) * (at - (int) at);
            if (r >= edge) return;
            float ribs = turn / .62f, off = Math.abs(ribs - Noise.floor(ribs + .5f)) * .62f * r, rim = r / edge;
            float rib  = turn > 2.8f ? 0 : Noise.smooth(.020f * (1.15f - rim), .006f * (1.15f - rim), off);
            float bulge = Math.min(1, off * 9);
            int   c = Foliage.shade(colour, (1 + light * side) * (.90f + .20f * bulge));
            c = Painting.mix(c, vein, .5f * rib);
            c = Painting.mix(c, vein, .25f * Noise.smooth(.93f, 1, rim));
            p.put(i, z + .012f * bulge * (1 - rim) + .02f * (1 - r), c);
        });
    }

    // ---- The thickets ------------------------------------------------------

    static final List<Accent> ALL = List.of(
            Accent.of("Bramble",             Sort.THICKET, Damp.ANY, Warmth.MILD, 2.6,  .9, Thickets::bramble,       COAST_GRASS, GRASSLAND, CLEARING, LIGHT_CANOPY).sand(Accent.OnSand.ANYWHERE),
            Accent.of("Thorn tangle",        Sort.THICKET, Damp.DRY, Warmth.HOT,  2.4, 1.0, Thickets::thornTangle,   DRY_SCRUB, COAST_GRASS, GRASSLAND).sand(Accent.OnSand.ANYWHERE),
            Accent.of("Creeping juniper",    Sort.THICKET, Damp.ANY, Warmth.COOL, 2.6,  .5, Thickets::juniper,       COAST_GRASS, CLOUD_FOREST, DRY_SCRUB),
            Accent.of("Beach rose",          Sort.THICKET, Damp.ANY, Warmth.MILD, 2.2, 1.0, Thickets::beachRose,     SAND, COAST_GRASS, ROCKY_BEACH),
            Accent.of("Gorse",               Sort.THICKET, Damp.DRY, Warmth.MILD, 2.0, 1.3, Thickets::gorse,         COAST_GRASS, GRASSLAND),
            Accent.of("Vine tangle",         Sort.THICKET, Damp.WET, Warmth.HOT,  3.0,  .8, Thickets::vineTangle,    DENSE_JUNGLE, SWAMP_FOREST, LIGHT_CANOPY, CLEARING),
            Accent.of("Beach morning glory", Sort.THICKET, Damp.ANY, Warmth.HOT,  3.2,  .3, Thickets::morningGlory,  SAND, COAST_GRASS).sand(Accent.OnSand.SELDOM_FAR_BACK),
            Accent.of("Marsh thicket",       Sort.THICKET, Damp.WET, Warmth.MILD, 2.6, 1.3, Thickets::marshThicket,  SWAMP_FOREST, GRASSLAND, CLEARING).only(Accent.Place.WATERSIDE),
            Accent.of("Blueberry heath",     Sort.THICKET, Damp.ANY, Warmth.COOL, 1.8,  .5, Thickets::blueberry,     CLOUD_FOREST, CLEARING, LIGHT_CANOPY, GRASSLAND),
            Accent.of("Nettle patch",        Sort.THICKET, Damp.WET, Warmth.MILD, 1.9, 1.1, Thickets::nettles,       CLEARING, LIGHT_CANOPY, SWAMP_FOREST, DENSE_JUNGLE));

    /** A closed mound of dark leaves, with canes that arch out of it and touch the ground again. */
    private static void bramble(Maker m) {
        m.light(.45, .5);
        List<Heap> heaps = heaps(m, 3 + m.variant, 2.15, .66 + .05 * m.variant);
        cores(m, heaps, 0x1C2814, .70);
        cover(m, heaps, 66 - 3 * m.variant, .20, (at, out) -> {
            V way = V.UP.times(-.25).plus(out, .5).plus(m.anyWay(), .9);
            leaves(m, Skin.of(BRAMBLE), at, way, out.plus(m.anyWay(), .45), m.range(.36, .50), m.range(.1, .7));
        });
        m.round(new V(0, -.4, 0), 0, 1);
        Skin   cane  = Skin.of(Bark.PEELING).colour(0x7C5C58);
        double begin = m.angle();
        for (int k = 0; k < 13; k++) {
            V    foot = V.towards(begin + Maker.GOLDEN * k + m.range(-1.6, 1.6), 0).times(m.range(0, .75)), end = V.towards(begin + Maker.GOLDEN * k, 0).times(m.range(.95, 1.34));
            Limb limb = arch(m, foot, end, m.range(.50, .88), .12, 0, 10, .011, .004);
            m.wood(limb, cane, 4);
            for (double t = .30; t < 1; t += .11) {
                V at = limb.point(t), side = V.towards(m.angle(), m.range(-.7, .3)).plus(limb.direction(t), .5);
                m.frond(Skin.of(BRAMBLE).colour(m.vary(0x868684, .14, .05)), at, side, m.astray(V.UP, .7), m.range(.26, .36), .34, m.range(.3, 1.0), .08, 2);
            }
        }
    }

    /** Grey canes that go to and fro through each other, and thorny twigs between them. */
    private static void thornTangle(Maker m) {
        m.light(.42, .65);
        m.round(new V(0, -.3, 0), 0, 1);
        Skin   wood = Skin.of(Bark.STRINGY).colour(0x8A8078).bleached(.45);
        double begin = m.angle(), high = .92 + .06 * m.variant;
        int    canes = 24 + 3 * m.variant;
        for (int k = 0; k < canes; k++) {
            double a = begin + Maker.GOLDEN * k, r = m.range(.30, 1.10), b = a + m.range(1.2, 4.8), q = m.range(.45, 1.12);
            Limb   limb = arch(m, V.towards(a, 0).times(r), V.towards(b, 0).times(q), high * (k % 3 == 0 ? m.range(.15, .4) : m.range(.45, .92)), .13, .045, 11, .011, .005);
            m.wood(limb, wood, 4);
            for (int j = 0; j < 13; j++) {
                double t = (j + m.range(0, 1)) / 13, size = m.range(.30, .48);
                V      at = limb.point(t), way = V.towards(m.angle(), m.range(-.1, .9));
                if (at.y() + size * way.y() > high * 1.08) way = new V(way.x(), -.1, way.z());
                m.frond(Skin.of(THORNS).colour(m.vary(0x808080, .20, .05)), at, way, m.anyWay(), size, size, m.range(-.5, .5), .05, 2);
            }
        }
    }

    /** Boughs that creep outward on the ground, with sprays that lie over each other and lift their tips. */
    private static void juniper(Maker m) {
        m.light(.75, .15);
        m.round(new V(0, -1.6, 0), 0, 1);
        Skin   wood = Skin.of(Bark.STRINGY).colour(0x7A6C60), spray = Skin.of(JUNIPER);
        double one = m.angle(), two = m.angle(), begin = m.angle();
        int    sprays = 430 + 40 * m.variant, tint = m.variant == 1 ? 0x747A66 : 0x6A7472;
        m.mat(Skin.plain(0x22342C), new V(0, 0, 0), .78, .13, .3, 6, 20);
        for (int k = 0; k < 9; k++) {
            m.wood(arch(m, V.towards(m.angle(), 0).times(.08), V.towards(begin + Maker.TURN * k / 9, 0).times(m.range(.7, 1.0)), m.range(.08, .15), .08, 0, 6, .016, .005), wood, 4);
        }
        for (int k = 0; k < sprays; k++) {
            double s = (k + .5) / sprays, a = begin + Maker.GOLDEN * k, edge = 1.02 * (1 + .17 * Math.sin((2 + m.variant) * a + one) + .10 * Math.sin(5 * a + two));
            double hump = .05 * Math.sin(4.1 * a + 9 * s + two), up = .03 + (.24 + hump) * (1 - s) + m.range(0, .04), size = m.range(.24, .38);
            V      at = V.towards(a, 0).times(edge * Math.sqrt(s)).plus(V.UP, up), way = V.towards(a + m.range(-.8, .8), m.range(.05, .45) + .35 * (1 - s));
            m.frond(spray.colour(m.vary(tint, .20, .05)), at.plus(way, -.12), way, m.astray(V.UP, .45), size, size, m.range(.3, 1.0), .10, 2);
            if (m.variant != 2 && m.chance(.05)) {
                for (int i = 0; i < 3; i++) berry(m, at.plus(way, size * .2).plus(m.anyWay(), .03), m.range(.011, .015), 0x6478A4);
            }
        }
    }

    /** Round heaps of fresh green, leaf by leaf, some with pink flowers and some with hips. */
    private static void beachRose(Maker m) {
        m.light(.50, .5);
        List<Heap> heaps = heaps(m, 3 + (m.variant + 1) % 3, 2.0, .90 + .05 * m.variant);
        cores(m, heaps, 0x223018, .64);
        double flowers = new double[] {.17, .05, .006}[m.variant], hips = new double[] {0, .06, .12}[m.variant];
        cover(m, heaps, m.variant == 1 ? 47 : 60, .22, (at, out) -> {
            double size = m.range(.36, .50);
            Skin   skin = Skin.of(ROSE).colour(m.vary(0x868680, .13, .04));
            if (m.chance(.3)) m.frond(skin, at.plus(out, -.72 * size), m.astray(out.plus(V.UP, .4), .7), m.anyWay(), size, size, m.range(-.3, .5), .12, 2);
            else m.dome(skin, at, out.plus(V.UP, .2).plus(m.anyWay(), .55), size);
            if (at.y() < .25) return;
            if (m.chance(flowers)) rose(m, at.plus(out, .07), m.astray(out.plus(V.UP, .5), .5), m.range(.050, .064), m.pick(0xC8467E, 0xD4609A, 0xDC84AC));
            if (m.chance(hips)) {
                for (int k = m.count(1, 3); k > 0; k--) {
                    m.turned(Skin.plain(m.vary(0xB4301C, .15, .05)), at.plus(out, .09).plus(m.anyWay(), .05), m.astray(out, .8), new double[] {0, .020, .017, .006}, new double[] {0, .010, .026, .038}, 5);
                }
            }
        });
    }

    /** Steep bristling heaps, dark, with yellow flowers where the sun reaches. */
    private static void gorse(Maker m) {
        m.light(.40, .7);
        List<Heap> heaps = heaps(m, 3 + m.variant % 2, 1.65, 1.12 + .05 * m.variant);
        cores(m, heaps, 0x26361C, .60);
        double flowers = new double[] {.40, .20, .015}[m.variant];
        cover(m, heaps, m.variant == 2 ? 94 : 73, .20, (at, out) -> {
            boolean lies = m.chance(.5);
            V       way  = lies ? V.UP.plus(m.anyWay(), .9).square(out).plus(out, .25) : m.astray(out.plus(V.UP, .55), .6);
            double  size = m.range(.28, .42);
            leaves(m, Skin.of(GORSE), lies ? at.plus(out, -.05) : at, way, lies ? out : m.anyWay(), size, lies ? -.3 : m.range(-.3, .3));
            if (m.chance(flowers * Noise.smooth(.35f, .95f, (float) at.y()))) {
                for (int k = 0; k < 7; k++) {
                    V foot = at.plus(way, size * m.range(-.1, .42)).plus(m.anyWay(), .025);
                    m.turned(Skin.plain(m.vary(0xF4CC1C, .10, .04)), foot, m.astray(way, 1.3), new double[] {.019, .004}, new double[] {0, .034}, 4);
                }
            }
        });
    }

    /** Lianas in loops over a heap of leaves that has grown over the older ones. */
    private static void vineTangle(Maker m) {
        m.light(.42, .5);
        List<Heap> heaps = heaps(m, 4 + m.variant % 2, 2.65, .52 + .05 * m.variant);
        cores(m, heaps, 0x18220F, .72);
        cover(m, heaps, 46, .30, (at, out) -> {
            V way = V.UP.times(-.5).plus(out, .4).plus(m.anyWay(), .9);
            leaves(m, Skin.of(HEARTS), at, way, out.plus(m.anyWay(), .4), m.range(.46, .66), m.range(.1, .7));
        });
        m.round(new V(0, -.4, 0), 0, 1);
        Skin   liana = Skin.of(Bark.STRINGY).colour(0x84887C).bleached(.25).mossy(.45);
        double begin = m.angle();
        for (int k = 0; k < 13; k++) {
            double a = begin + Maker.GOLDEN * k, b = a + m.range(.7, 2.6), thick = k < 5 ? m.range(.026, .036) : m.range(.012, .020);
            Limb   limb = arch(m, V.towards(a, 0).times(m.range(.5, 1.35)), V.towards(b, 0).times(m.range(.4, 1.3)), m.range(.62, .92), .16, 0, 12, thick, thick * .8);
            m.wood(limb, liana, thick > .025 ? 6 : 4);
            for (int j = 0; j < 4; j++) {
                double t = m.range(.15, .9);
                V      way = V.towards(m.angle(), m.range(-.9, .1));
                m.frond(Skin.of(HEARTS).colour(m.vary(0x888880, .12, .04)), limb.point(t), way, V.UP.plus(m.anyWay(), .4), m.range(.36, .5), .46, m.range(.3, 1.0), .06, 2);
            }
        }
    }

    /** Runners over open sand, away from one root, with leaves that stand up from them two by two. */
    private static void morningGlory(Maker m) {
        m.light(.85, .08);
        m.round(new V(0, -1.6, 0), 0, 1);
        Skin       runner = Skin.plain(0x7A5038);
        List<Limb> limbs = new ArrayList<>();
        double     begin = m.angle();
        int        runners = 15 + m.variant, first = 7 + m.variant;
        for (int k = 0; k < runners; k++) {
            // the later ones fork off from those before
            boolean forks = k >= first;
            V       from = forks ? limbs.get(k - first).point(m.range(.20, .5)) : V.towards(m.angle(), 0).times(.04);
            double  a = forks ? Math.atan2(from.z(), from.x()) + (k % 2 == 0 ? 1 : -1) * m.range(.30, .60) : begin + Maker.TURN * (k + m.range(-.3, .3)) / first;
            Limb    limb = arch(m, from, V.towards(a, 0).times(m.range(1.10, 1.62)), .05, .20, 0, 6, .009, .004);
            limbs.add(limb);
            m.wood(limb, runner, 4);
            int leaves = (int) ((15 - m.variant) * limb.length());
            for (int j = 0; j < leaves; j++) {
                double t = (j + m.range(.2, .8)) / leaves, size = m.range(.125, .185) * (1.1 - .40 * t);
                V      along = limb.direction(t), side = along.cross(V.UP).times(j % 2 == 0 ? 1 : -1);
                V      way = side.plus(along, m.range(-.3, .9)).plus(V.UP, m.range(.2, 1.1)).unit();
                notched(m, limb.point(t), way, V.UP.plus(m.anyWay(), .35), size, m.vary(m.chance(.03) ? 0x968C40 : 0x4C7C38, .18, .05));
                if (m.chance(.05)) funnel(m, limb.point(t), m.astray(V.UP, .7), m.range(.95, 1.25));
            }
        }
    }

    /** Red rods side by side out of black mud, full of narrow leaves from the knee up. */
    private static void marshThicket(Maker m) {
        m.light(.62, .3);
        m.round(new V(0, -.6, 0), 0, 1);
        Skin rod = Skin.of(Bark.PEELING).colour(0xB05C54);
        m.mat(Skin.moss(0x40381F), new V(0, 0, 0), .66, .07, .4, 7, 28);
        m.light(.22, .75);
        double begin = m.angle(), lean = m.range(.03, .10), to = m.angle();
        int    rods = 74 + 6 * m.variant;
        for (int k = 0; k < rods; k++) {
            double r = .92 * Math.sqrt((k + .5) / rods), a = begin + Maker.GOLDEN * k, high = (1.22 - .40 * r * r) * m.range(.66, 1.04);
            V      foot = V.towards(a, 0).times(r).plus(m.anyWay(), .05);
            foot = new V(foot.x(), -.02, foot.z());
            V      top = foot.plus(V.towards(a, 0), .24 * r + m.range(-.12, .10)).plus(V.towards(to, 0), lean).plus(V.UP, high * .84);
            Limb   limb = arch(m, foot, top, 0, .035, 0, 3, .011, .005);
            m.wood(limb, rod, 4);
            for (int j = 0; j < 5; j++) {
                double t = .30 + .70 * j / 4, size = m.range(.30, .42);
                V      way = j == 4 ? limb.direction(1) : V.towards(m.angle(), m.range(.5, 1.1));
                m.frond(Skin.of(LANCES).colour(m.vary(0x808080, .15, .05)), limb.point(t).plus(way, -.04), way, m.anyWay(), size, size, m.range(.1, .7), .10, 2);
            }
        }
    }

    /** Cushions side by side, each of its own colour, from green to wine red. */
    private static void blueberry(Maker m) {
        m.light(.60, .25);
        int[]      tints = {0x7C7E78, 0xA86478, 0xB43478, 0xA05070, 0x8C8470, 0x747C70};
        List<Heap> heaps = heaps(m, 7 + m.variant, 1.75, .44);
        int        first = m.count(0, 5);
        for (int k = 0; k < heaps.size(); k++) {
            int  tint = tints[(first + k) % tints.length], other = tints[(first + k + 1 + m.variant) % tints.length];
            Heap heap = heaps.get(k);
            cores(m, List.of(heap), 0x322E1C, .64);
            cover(m, List.of(heap), 70 - 4 * m.variant, .16, (at, out) -> {
                double size = m.range(.21, .31);
                Skin   skin = Skin.of(ROSE).colour(m.vary(Painting.mix(tint, other, (float) m.range(-.2, .8)), .16, .05));
                if (m.chance(.45)) m.frond(skin, at.plus(out, -.72 * size), m.astray(out.plus(V.UP, .8), .6), m.anyWay(), size, size, m.range(-.3, .4), .12, 1);
                else m.dome(skin, at, out.plus(V.UP, .2).plus(m.anyWay(), .6), size);
                if (m.chance(.07)) for (int i = 0; i < 2; i++) berry(m, at.plus(out, .035).plus(m.anyWay(), .02), m.range(.010, .013), 0x46588C);
            });
        }
    }

    /** Stems close together, straight up, with crossed pairs of leaves in tiers that get smaller. */
    private static void nettles(Maker m) {
        m.light(.28, .7);
        m.round(new V(0, -.7, 0), 0, 1);
        Skin   stem = Skin.plain(0x6A7038);
        double begin = m.angle();
        int    stems = 50 + 5 * m.variant;
        for (int k = 0; k < stems; k++) {
            double a = begin + Maker.GOLDEN * k, r = (.76 + .11 * Math.sin((2 + m.variant) * a)) * Math.sqrt((k + .5) / stems), high = (1.08 - .45 * r * r) * m.range(.72, 1.06);
            V      foot = V.towards(a, 0).times(r).plus(V.UP, -.02), top = foot.plus(V.towards(a, 0), .16 * r).plus(m.anyWay(), .09);
            Limb   limb = arch(m, foot, new V(top.x(), high, top.z()), 0, .02, 0, 3, .008, .004);
            m.wood(limb, stem, 4);
            int    tiers = high > .8 ? 7 : 6;
            double turn = m.angle();
            for (int j = 0; j < tiers; j++) {
                double t = .22 + .78 * j / (tiers - 1), size = (.40 - .20 * t * t) * m.range(.85, 1.1);
                V      up = m.astray(V.UP.plus(limb.direction(t)), .35);
                m.dome(Skin.of(NETTLE).colour(m.vary(j == tiers - 1 ? 0x989888 : 0x808080, .12, .04)), limb.point(t), up, V.towards(turn + j * Maker.TURN / 8, 0), size, .20, 2);
            }
        }
    }

    // ---- What they are made of ---------------------------------------------

    /** Half of a lumpy ball that stands on the ground. */
    private record Heap(V middle, V radii) { }

    /** A large one and smaller ones that lean on it from all sides, within {@code across}. */
    private static List<Heap> heaps(Maker m, int count, double across, double high) {
        List<Heap> heaps = new ArrayList<>();
        double     begin = m.angle(), reach = across / 2;
        for (int k = 0; k < count; k++) {
            double size = k == 0 ? m.range(.66, .74) : m.range(.38, .56), off = k == 0 ? .08 : reach * (1 - size) * m.range(.9, 1.05);
            double a = begin + Maker.TURN * (k + m.range(-.2, .2)) / Math.max(1, count - 1), up = high * (k == 0 ? 1 : m.range(.60, .90));
            heaps.add(new Heap(V.towards(a, 0).times(off).plus(V.UP, .25 * up), new V(reach * size * m.range(.9, 1.1), .75 * up, reach * size * m.range(.9, 1.1))));
        }
        return heaps;
    }

    /** What one sees between the leaves: the dark. */
    private static void cores(Maker m, List<Heap> heaps, int colour, double share) {
        for (Heap heap : heaps) {
            m.round(heap.middle, 0, 1);
            m.lump(Skin.plain(colour), heap.middle, heap.radii.times(share), .12, 5, -.5, 12);
        }
    }

    /**
     * Lays something all over heaps, but not where one is inside another.
     *
     * @param dense how many to a square metre
     * @param lumpy how far the outside comes and goes, as a share
     * @param lay   gets the place and the way out of the heap
     */
    private static void cover(Maker m, List<Heap> heaps, double dense, double lumpy, BiConsumer<V, V> lay) {
        for (Heap heap : heaps) {
            V      r = heap.radii, a = m.anyWay().times(5), b = m.anyWay().times(4), c = m.anyWay().times(7);
            double begin = m.angle(), most = Math.max(r.x(), r.y());
            int    count = (int) (dense * Maker.TURN * 1.35 * r.x() * most);
            m.round(heap.middle.plus(V.UP, -.5 * r.y()), 0, 1);
            for (int k = 0; k < count; k++) {
                double y = 1 - 1.35 * (k + .5) / count, turn = begin + Maker.GOLDEN * k + m.range(-.3, .3), flat = Math.sqrt(1 - y * y);
                // a flat heap has more of its surface on top than a ball, and a steep one at its sides
                if (!m.chance(Math.hypot(r.x() * y, r.y() * flat) / most)) continue;
                V      way = new V(flat * Math.cos(turn), y, flat * Math.sin(turn));
                double far = 1 + lumpy * (.5 * Math.sin(way.dot(a) + 1) + .5 * Math.sin(way.dot(b) + 2) + .35 * Math.sin(way.dot(c))) - m.range(0, .14);
                V      at = heap.middle.plus(new V(way.x() * r.x(), way.y() * r.y(), way.z() * r.z()), far);
                if (at.y() < .04 || within(at, heap, heaps)) continue;
                lay.accept(at, new V(way.x() / r.x(), way.y() / r.y(), way.z() / r.z()).unit());
            }
        }
    }

    private static boolean within(V at, Heap own, List<Heap> heaps) {
        for (Heap h : heaps) {
            V d = at.minus(h.middle);
            if (h != own && new V(d.x() / h.radii.x(), d.y() / h.radii.y(), d.z() / h.radii.z()).length() < .70) return true;
        }
        return false;
    }

    /** One picture with its middle at a point. */
    private static void leaves(Maker m, Skin picture, V at, V way, V facing, double size, double droop) {
        way = way.unit();
        m.frond(picture.colour(m.vary(picture.colour(), .15, .05)), at.plus(way, -.5 * size), way, facing, size, size, droop, .10, 2);
    }

    /**
     * Wood from one point over to another, which unlike what {@link Maker#limb} grows ends where it is told.
     *
     * @param high   metres that its middle stands above the line between them
     * @param stray  metres that it wanders from its way, and less up and down if it is flat
     * @param zigzag metres that every other of its {@code pieces} is off to one side
     */
    private static Limb arch(Maker m, V from, V to, double high, double stray, double zigzag, int pieces, double thick, double thin) {
        V[]      at = new V[pieces + 1];
        double[] radius = new double[pieces + 1];
        V        side = to.minus(from).unit().cross(V.UP).plus(m.anyWay(), .3).unit(), wave = m.anyWay(), other = m.anyWay();
        double   turn = m.angle(), rise = Math.min(1, 2 * high / stray);
        wave  = new V(wave.x(), wave.y() * rise, wave.z()).times(stray);
        other = new V(other.x(), other.y() * rise, other.z()).times(stray * .7);
        for (int i = 0; i <= pieces; i++) {
            double s = i / (double) pieces, free = Math.sin(Math.PI * s);
            V      p = from.plus(to.minus(from), s).plus(V.UP, 4 * high * s * (1 - s)).plus(wave, free * Math.sin(5 * s + turn)).plus(other, free * Math.sin(11 * s + turn))
                    .plus(m.astray(side, .5), i % 2 == 0 ? zigzag : -zigzag);
            at[i]     = i == 0 ? from : new V(p.x(), Math.max(thin, p.y()), p.z());
            radius[i] = thick + (thin - thick) * s;
        }
        return new Limb(at, radius);
    }

    private static void berry(Maker m, V at, double radius, int colour) {
        m.turned(Skin.plain(m.vary(colour, .15, .05)), at, V.UP, new double[] {0, radius, 0}, new double[] {-radius, 0, radius}, 5);
    }

    /** An open flower of five notched petals round a yellow middle. */
    private static void rose(Maker m, V at, V facing, double size, int colour) {
        double[] edge = {.60, .98, .90, .98};
        V        right = m.anyWay().square(facing.unit()), up = facing.unit().cross(right);
        V[][]    ring = new V[2][20];
        for (int i = 0; i < 20; i++) {
            double a = Maker.TURN * i / 20;
            V      out = right.times(Math.cos(a)).plus(up, Math.sin(a));
            ring[0][i] = at.plus(out, size * edge[i % 4]).plus(facing.unit(), size * .30);
            ring[1][i] = at.plus(out, size * .16);
        }
        m.sheet(ring, at.plus(facing.unit(), -size), Skin.plain(m.vary(colour, .08, .03)).rough(.1));
        m.turned(Skin.plain(0xD8B040), at, facing, new double[] {.26 * size, .20 * size, 0}, new double[] {.05 * size, .22 * size, .26 * size}, 5);
    }

    /** A flower like a trumpet, violet. */
    private static void funnel(Maker m, V at, V way, double size) {
        int violet = m.vary(0xBC78D4, .08, .03);
        m.turned(Skin.plain(violet).rough(.1), at, way, new double[] {.006 * size, .010 * size, .052 * size}, new double[] {0, .080 * size, .125 * size}, 6);
        m.turned(Skin.plain(Painting.mix(violet, 0xF0D0F4, .3f)).rough(.1), at, way, new double[] {.052 * size, .006 * size}, new double[] {.126 * size, .105 * size}, 6);
    }

    /** One thick round leaf with a notch in its tip, folded a little along its middle. */
    private static void notched(Maker m, V foot, V way, V facing, double size, int colour) {
        double[] along = {0, .20, .58, .92, .84, .92, .58, .20}, across = {0, .36, .52, .30, 0, -.30, -.52, -.36};
        V        up = facing.square(way), right = way.cross(up);
        V[][]    ring = new V[2][8];
        for (int i = 0; i < 8; i++) {
            ring[0][i] = foot.plus(way, size * along[i]).plus(right, size * across[i]).plus(up, size * (.45 * Math.abs(across[i]) - .25 * along[i] * along[i]));
            ring[1][i] = foot.plus(way, size * (.08 + .74 * along[i])).plus(up, -.14 * size * along[i] * along[i]);
        }
        m.sheet(ring, foot.plus(up, -size), Skin.plain(colour).rough(.15));
    }

    private Thickets() { }
}
