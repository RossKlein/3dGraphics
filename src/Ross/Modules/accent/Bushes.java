package Ross.Modules.accent;

import Ross.Modules.accent.Accent.Damp;
import Ross.Modules.accent.Accent.Sort;
import Ross.Modules.accent.Accent.Warmth;
import Ross.Modules.texture.Painting;
import Ross.Modules.tree.Bark;
import Ross.Modules.tree.Foliage;
import Ross.Modules.tree.Limb;
import Ross.Modules.tree.V;

import java.util.List;

import static Ross.Modules.world.terrain.region.Biome.*;

/** Large bushes, taller than the grass round them. */
final class Bushes {

    // ---- Pictures ----------------------------------------------------------

    private static final Picture ROUND_LEAVES = new Picture("round-leaves", 1, .70f, Bushes::roundLeaves);
    private static final Picture ROUND_DARK   = new Picture("round-dark-leaves", 1, .70f, Bushes::roundDarkLeaves);
    private static final Picture SEA_GRAPE    = new Picture("sea-grape-leaves", 1, .80f, Bushes::seaGrapeLeaves);
    private static final Picture BROAD        = new Picture("broad-leaves", 1, .90f, Bushes::broadLeaves);
    private static final Picture WHORL        = new Picture("rhododendron-whorl", 1, .50f, Bushes::whorl);
    private static final Picture ELDER        = new Picture("elder-leaves", 1, .60f, Bushes::elderLeaves);
    private static final Picture OAK          = new Picture("oak-twig", 1, .40f, Bushes::oakTwig);
    private static final Picture BLOSSOM      = new Picture("elder-blossom", 1, .30f, Bushes::blossom);
    private static final Picture WILLOW       = new Picture("willow-rods", 1, .52f, Bushes::willowRods);

    static final List<Picture> PICTURES = List.of(ROUND_LEAVES, SEA_GRAPE, BROAD, WHORL, ELDER, OAK, BLOSSOM, WILLOW, ROUND_DARK);

    private static void roundLeaves(Painting p) { roundLeaves(p, 0x24401C); }

    /** Not as dark at the rim: the round bush is dense and dark enough by the shade within it. */
    private static void roundDarkLeaves(Painting p) { roundLeaves(p, 0x365625); }

    /** @param rim the colour of the outermost leaves, which lie below the others */
    private static void roundLeaves(Painting p, int rim) {
        Foliage.Form form = new Foliage.Form(.55f, .60f, .02f, 7, .4f, .0006f, .03f);
        Bunch.round(p, 95, .10f, (on, x, y, heading, z, s) -> {
            float length = on.range(.080f, .115f);
            Foliage.leaf(on, x, y, heading, length, length * .62f, on.range(-.08f, .08f), form, z,
                    on.vary(Painting.mix(rim, 0x4C7430, s), .14f, .04f), 0x9DB46A);
        });
    }

    /** Stiff leaves as round as plates, with red ribs; the old ones turn orange. */
    private static void seaGrapeLeaves(Painting p) {
        Foliage.Form form = new Foliage.Form(.40f, .44f, 0, 5, .3f, .0014f, .02f);
        Bunch.round(p, 26, .19f, (on, x, y, heading, z, s) -> {
            float length = on.range(.145f, .195f);
            int   colour = s > .10f && s < .14f ? 0xB8702E : Painting.mix(0x36603A, 0x7E9E58, on.range(0, .55f) + .45f * s);
            Foliage.leaf(on, x, y, heading, length, length * on.range(.98f, 1.12f), 0, form, z, on.vary(colour, .12f, .05f), 0xC8563C);
        });
    }

    /** A twig with large glossy leaves by turns, for tiers. */
    private static void broadLeaves(Painting p) {
        Foliage.Form form = new Foliage.Form(.62f, .60f, .10f, 9, .5f, .0016f, .02f);
        Bunch.stem(p, 5, .46f, .014f, 0x6A7440, 1.25f, .15f, (on, x, y, heading, z, s) -> {
            float length = on.range(.38f, .42f) * (1 - .12f * s);
            Foliage.stalked(on, x, y, heading, .03f, length, length * .50f, form, z, on.vary(Painting.mix(0x1F4A22, 0x3E7A34, s), .10f, .03f), 0xA8C070);
        });
    }

    /** Long leathery leaves round the end of a twig, seen from its tip. */
    private static void whorl(Painting p) {
        Foliage.Form form = new Foliage.Form(.60f, .42f, .03f, 11, .3f, .0005f, .01f);
        float        m = p.metres / 2;
        for (int k = 0; k < 17; k++) {
            boolean under = k < 9;
            float   a = under ? k * .698f + p.range(-.10f, .10f) : k * .785f + .35f + p.range(-.14f, .14f), length = under ? p.range(.215f, .24f) : p.range(.14f, .18f);
            Foliage.stalked(p, m, m, a, .012f, length - .012f, length * .33f, form, under ? .02f + .002f * (k % 3) : .05f + .002f * (k % 3),
                    p.vary(under ? 0x2E5530 : 0x4F7A40, .10f, .04f), 0xB8C880);
        }
    }

    /** A shoot with pairs of feathered leaves. */
    private static void elderLeaves(Painting p) {
        Foliage.Form form = new Foliage.Form(.60f, .75f, .06f, 7, .5f, .0006f, .05f);
        float        x = p.metres / 2;
        for (int k = 0; k < 4; k++) {
            float y = .02f + .115f * k, size = 1 - .12f * k;
            Foliage.twig(p, x, y - .02f, Bunch.UP, .13f, .008f, 0x7E8A50, .03f + .01f * k);
            for (int side = -1; side <= 1; side += 2) {
                Foliage.feather(p, x, y, Bunch.UP + side * (1.15f - .20f * k), .19f * size, side * -.3f, 2, .115f * size, .52f, form,
                        .03f + .012f * k, 0x3A6A2A, 0x74A244);
            }
        }
        Foliage.feather(p, x, .44f, Bunch.UP, .06f, 0, 1, .085f, .50f, form, .09f, 0x3A6A2A, 0x74A244);
    }

    /** Crooked twigs with small lobed leaves, dull, some of them brown. */
    private static void oakTwig(Painting p) {
        Foliage.Form form = new Foliage.Form(.70f, .40f, 0, 5, .4f, .0008f, .95f);
        for (int k = 0; k < 3; k++) {
            float bend = (k - 1) * 1.35f;
            Bunch.stem(p, 8, .30f - .03f * Math.abs(k - 1), .006f, 0x75685A, 1.1f, bend, (on, x, y, heading, z, s) -> {
                float length = on.range(.068f, .098f);
                int   colour = on.chance(.14) ? on.pick(0x94703C, 0x7E5830) : Painting.mix(0x464E26, 0x8C9250, on.range(0, 1));
                Foliage.leaf(on, x, y, heading, length, length * .56f, on.range(-.08f, .08f), form, z, on.vary(colour, .12f, .04f), 0xB0B07C);
            });
        }
    }

    /** A head of many small white flowers with five petals. Coloured, it does for other flowers and for berries too. */
    private static void blossom(Painting p) {
        float m = p.metres / 2;
        for (int k = 0; k < 90; k++) {
            float s = (k + .5f) / 90, r = .122f * (float) Math.sqrt(1 - s) * p.range(.9f, 1.08f), a = 2.39996f * k;
            float x = m + r * Bunch.cos(a), y = m + r * Bunch.sin(a), z = .02f + .03f * s + p.range(0, .006f), turn = p.angle();
            int   petal = p.vary(0xE4E0CC, .06f, .03f);
            for (int j = 0; j < 5; j++) {
                float b = turn + 1.2566f * j, px = x + .0085f * Bunch.cos(b), py = y + .0085f * Bunch.sin(b);
                p.around(px, py, .0085f, (i, dx, dy) -> p.put(i, z + 25 * (dx * dx + dy * dy), petal));
            }
            p.around(x, y, .0042f, (i, dx, dy) -> p.put(i, z + .006f, 0xC4B468));
        }
    }

    /** Thin rods with narrow leaves close to them. */
    private static void willowRods(Painting p) {
        Foliage.Form form = new Foliage.Form(.70f, .80f, .08f, 5, .8f, .0002f, .01f);
        for (int k = 0; k < 3; k++) {
            float bend = (k - 1) * .95f;
            Bunch.stem(p, 17, .43f - .03f * Math.abs(k - 1), .005f, 0x9A8E50, .85f, bend, (on, x, y, heading, z, s) -> {
                float length = on.range(.105f, .145f) * (1 - .25f * s);
                Foliage.leaf(on, x, y, heading, length, length * .17f, on.range(-.10f, .10f), form, z,
                        on.vary(Painting.mix(0x5E7C4C, 0xA0B486, on.range(0, 1)), .10f, .03f), 0xC8D4A8);
            });
        }
    }

    // ---- The bushes --------------------------------------------------------

    static final List<Accent> ALL = List.of(
            Accent.of("Round dark bush",     Sort.BUSH, Damp.ANY, Warmth.HOT,  3.4, 2.6, Bushes::roundDark,    GRASSLAND, DRY_SCRUB, COAST_GRASS, CLEARING),
            Accent.of("Sea grape",           Sort.BUSH, Damp.ANY, Warmth.HOT,  3.2, 2.2, Bushes::seaGrape,     SAND, ROCKY_BEACH, COAST_GRASS).sand(Accent.OnSand.SELDOM_FAR_BACK),
            Accent.of("Wind-sheared bush",   Sort.BUSH, Damp.DRY, Warmth.MILD, 3.2, 1.6, Bushes::windSheared,  COAST_GRASS, ROCKY_BEACH, DRY_SCRUB).only(Accent.Place.WINDY),
            Accent.of("Hibiscus",            Sort.BUSH, Damp.WET, Warmth.HOT,  2.6, 2.4, Bushes::hibiscus,     CLEARING, LIGHT_CANOPY, COAST_GRASS),
            Accent.of("Broad-leaved shrub",  Sort.BUSH, Damp.ANY, Warmth.HOT,  2.8, 2.6, Bushes::broadLeaved,  DENSE_JUNGLE, LIGHT_CANOPY, SWAMP_FOREST),
            Accent.of("Weeping willow bush", Sort.BUSH, Damp.WET, Warmth.MILD, 3.4, 2.6, Bushes::willow,       GRASSLAND, SWAMP_FOREST, CLEARING),
            Accent.of("Elder",               Sort.BUSH, Damp.ANY, Warmth.MILD, 2.8, 2.6, Bushes::elder,        CLEARING, LIGHT_CANOPY, GRASSLAND),
            Accent.of("Rhododendron",        Sort.BUSH, Damp.ANY, Warmth.COOL, 3.0, 2.3, Bushes::rhododendron, CLOUD_FOREST, LIGHT_CANOPY),
            Accent.of("Bamboo clump",        Sort.BUSH, Damp.WET, Warmth.HOT,  2.4, 4.0, Bushes::bamboo,       CLEARING, LIGHT_CANOPY, CLOUD_FOREST),
            Accent.of("Dry oak scrub",       Sort.BUSH, Damp.DRY, Warmth.HOT,  3.0, 2.0, Bushes::oakScrub,     GRASSLAND, DRY_SCRUB, CLEARING),
            Accent.of("Mangrove",            Sort.BUSH, Damp.WET, Warmth.HOT,  3.2, 2.6, Bushes::mangrove,     SWAMP_FOREST, SAND, ROCKY_BEACH).only(Accent.Place.WATERSIDE));

    /** One or two dense domes that touch the ground, as they stand alone in yellow grass. */
    private static void roundDark(Maker m) {
        int domes = 1 + m.variant;
        for (int k = 0; k < domes; k++) {
            double a = m.angle(), off = k == 0 ? 0 : m.range(.8, 1.1), size = k == 0 ? 1 : m.range(.6, .8);
            V      radii  = new V(1.45 * size, 1.25 * size, 1.4 * size), middle = new V(off * Math.cos(a), 1.05 * size, off * Math.sin(a));
            m.light(.45, 1.2);
            m.round(middle, 1.5 * size, .3);
            m.lump(Skin.plain(0x30481F), middle, radii.times(.70), .25, 5, -.95, 14);
            m.crown(Skin.of(ROUND_DARK), middle, radii, .58, (int) (280 * size * size), .26, -.75);
        }
    }

    /** Thick crooked stems that sprawl, and on them flat heads of stiff round leaves; one sees through below. */
    private static void seaGrape(Maker m) {
        m.light(.6, .8);
        Skin   bark  = Skin.of(Bark.PATCHWORK).colour(0x8A8078);
        int    heads = 6 + m.variant;
        double begin = m.angle(), tall = m.variant == 1 ? 1.35 : 1.6;
        for (int k = 0; k < heads; k++) {
            boolean low = k > 0 && k % 2 == 0;
            double  a = begin + Maker.TURN * k / (heads - 1) + m.range(-.25, .25), size = k == 0 ? 1.1 : m.range(.75, 1.0);
            V       top = V.towards(a, 0).times(k == 0 ? .25 : low ? m.range(.95, 1.15) : m.range(.65, .85)).plus(V.UP, k == 0 ? tall : low ? m.range(.60, .80) : m.range(1.05, 1.30));
            stem(m, V.towards(a + m.range(-.6, .6), 0).times(.18), top, .45, .055 * size, bark);
            head(m, Skin.of(SEA_GRAPE), 0x2C3A22, top, new V(.66, .44, .66).times(size), .68, 46, -.6);
        }
    }

    /** The wind of years has laid it over: low and bare where it comes from, a dense smooth slope behind. */
    private static void windSheared(Maker m) {
        m.light(.65, .5);
        double tilt = m.range(-.25, .25), high = 1.12 - .12 * m.variant;
        V      lee  = V.towards(tilt, 0), side = lee.cross(V.UP), foot = lee.times(-1.15);
        Skin   wood = Skin.of(Bark.STRINGY).bleached(.55), leaves = Skin.of(ROUND_LEAVES).colour(0xE0A4F0);
        for (int k = 0; k < 9; k++) {
            double s = (k + .5) / 9, wide = (k % 3 - 1) * (.16 + .46 * s) + m.range(-.08, .08), tall = (.22 + .34 * s) * high;
            V      top = lee.times(-.62 + 1.70 * s).plus(side, wide).plus(V.UP, (.34 + .52 * s) * high - .10 * Math.abs(k % 3 - 1) * s);
            stem(m, foot.plus(side, m.range(-.18, .18)).plus(lee, m.range(-.1, .25)), top, .10, .036, wood);
            head(m, leaves, 0x3E4434, top, new V(.50 + .06 * s, tall, .38 + .06 * s), .34, 50 + (int) (32 * s), -.85);
        }
        m.round(new V(0, -.3, 0), 0, 1);
        for (int k = 0; k < 9; k++) {
            V    way  = lee.times(-.5).plus(side, m.range(-.9, .9)).plus(V.UP, m.range(.35, .9));
            Limb dead = fewer(m.limb(foot.plus(side, m.range(-.2, .2)).plus(lee, m.range(0, .3)), way, m.range(.5, .8), .020, .006, 1.5, .5), 5);
            m.wood(dead, wood, 4);
            m.wood(fewer(m.limb(dead.point(.5), m.astray(lee.plus(V.UP), .8), .3, .010, .004, 1.0, 0), 3), wood, 4);
        }
    }

    /** Upright rods with fresh green leaves nearly down to the ground, and a few flowers as large as hands. */
    private static void hibiscus(Maker m) {
        m.light(.55, .8);
        V      low    = new V(0, .62, 0);
        Skin   leaves = Skin.of(ROUND_LEAVES).colour(0x949468), shoots = Skin.of(BROAD).colour(0xC49C68), wood = Skin.of(Bark.BUTTRESS).colour(0x88806C);
        int    rods   = 6 + m.variant, colour = m.variant == 1 ? 0xD8A428 : 0xB8202A;
        double begin  = m.angle();
        for (int k = 0; k < rods; k++) {
            boolean first = k == 0;
            double  a = begin + Maker.TURN * k / (rods - 1) + m.range(-.2, .2), tall = first ? 1.55 : (k % 2 == 0 ? m.range(.62, .85) : m.range(1.0, 1.30));
            V       top = V.towards(a, 0).times(first ? 0 : m.range(.45, .62)).plus(V.UP, tall), radii = new V(.44, .60, .44);
            stem(m, V.towards(a, 0).times(.12), top, .45, .028, wood);
            head(m, leaves, 0x34481F, top, radii, .38, 32, -.85);
            m.round(low, 1.5, .4);
            for (int j = 0; j < 18; j++) {
                V out = V.towards(m.angle(), m.range(-.3, 1.5)), at = on(top, radii, out, .80);
                double size = m.range(.34, .46);
                m.frond(shoots.colour(m.vary(shoots.colour(), .12, .05)), at, m.astray(out.plus(V.UP, .5), .4), m.anyWay(), size, size, m.range(-.2, .8), .1, 2);
            }
            for (int j = 0; j < 2; j++) {
                V out = V.towards(a + m.range(-1.3, 1.3), m.range(-.1, 1.1)), at = on(top, radii, out, 1.04);
                flower(m, at, m.astray(out.plus(V.UP, .2), .4), m.range(.11, .14), m.vary(colour, .12, .04));
            }
        }
    }

    /** Several stems with tiers of large dark leaves that shine. */
    private static void broadLeaved(Maker m) {
        m.light(.50, 1.0);
        m.round(new V(0, .8, 0), 1.3, .55);
        Skin   wood  = Skin.of(Bark.BUTTRESS).colour(0x706A58);
        int    stems = 6 + m.variant;
        double begin = m.angle();
        for (int k = 0; k < stems; k++) {
            double a = begin + Maker.TURN * k / (stems - 1) + m.range(-.3, .3), tall = k == 0 ? 2.45 - .2 * m.variant : m.range(1.3, 2.15);
            Limb   stem = m.limb(V.towards(a, 0).times(k == 0 ? 0 : .15).plus(V.UP, -.05), V.towards(a, k == 0 ? 1.5 : m.range(.95, 1.25)), tall, .035, .014, .5, .2);
            m.wood(fewer(stem, 7), wood, 6);
            for (double t = m.range(.18, .28); t < 1; t += .36 / tall) tier(m, stem.point(t), m.count(4, 5), .05, .35, m.range(.66, .82) * (1.12 - .3 * t));
            tier(m, stem.point(1), 6, .2, 1.0, .55);
        }
    }

    /** Twigs with large leaves all round a stem, {@code low} to {@code high} radians up from level. */
    private static void tier(Maker m, V at, int count, double low, double high, double size) {
        double turn = m.angle();
        for (int k = 0; k < count; k++) {
            V      way = V.towards(turn + Maker.TURN * k / count + m.range(-.25, .25), m.range(low, high));
            double long1 = size * m.range(.85, 1.1);
            m.frond(Skin.of(BROAD).colour(m.vary(0x808080, .16, .04)), at, way, V.UP, long1, long1, m.range(.6, 1.2), .12, 3);
        }
    }

    /** A fountain of thin rods that arch over and hang to the ground. */
    private static void willow(Maker m) {
        m.light(.55, .8);
        m.round(new V(0, .7, 0), 1.45, .45);
        Skin wood = Skin.of(Bark.CEDAR).colour(0x7C7868), rods = Skin.of(Bark.BUTTRESS).colour(0x8C8850);
        double tall = m.variant == 1 ? .8 : 1;
        for (int k = 0; k < 6; k++) m.wood(fewer(m.limb(V.towards(k * 1.05, 0).times(.10).plus(V.UP, -.05), V.towards(k * 1.05, 1.35), 1.45 * tall, .055, .022, .4, 0), 5), wood, 6);
        int count = 42 + 3 * m.variant;
        for (int k = 0; k < count; k++) {
            double a = Maker.GOLDEN * k, s = (k + .5) / count;
            V      way = V.towards(a + m.range(-.2, .2), 1.15 - .40 * s);
            Limb   rod = fewer(m.limb(V.towards(a, 0).times(.18).plus(V.UP, (1.55 - .95 * s + m.range(-.12, .12)) * tall), way, 1.85 * m.range(.85, 1.1), .015, .004, .2, -m.range(2.4, 2.9)), 6);
            m.wood(rod, rods, 4);
            for (double t = m.range(.03, .12); t < 1; t += .09) {
                V      at = rod.point(t), out = V.towards(m.angle(), 0);
                double long1 = Math.min(m.range(.50, .85), at.y() + .05);
                if (long1 < .2) break;
                V way1 = rod.direction(t).times(.55).plus(out, .40).plus(V.UP, -.35);
                m.frond(Skin.of(WILLOW).colour(m.vary(0x747C76, .16, .03)), at, way1, at.minus(new V(0, .6, 0)), long1, m.range(.27, .36), m.range(.3, .9), .14, 2);
            }
        }
    }

    /** Loose and round, of feathered leaves, with flat plates of cream flowers on top; the last one has berries instead. */
    private static void elder(Maker m) {
        m.light(.5, .9);
        Skin   bark = Skin.of(Bark.STRINGY).colour(0x8C8474), leaves = Skin.of(ELDER);
        int    heads = 9 + m.variant;
        double begin = m.angle();
        for (int k = 0; k < heads; k++) {
            double s = k / (heads - 1.0), a = begin + Maker.GOLDEN * k, size = m.range(.8, 1.1);
            V      top = V.towards(a, 0).times(.12 + .85 * Math.sqrt(s)).plus(V.UP, 1.95 - 1.25 * s + m.range(-.15, .15)), radii = new V(.52, .46, .52).times(size);
            stem(m, V.towards(a, 0).times(.12), top, .45, .030, bark);
            head(m, leaves, 0x30481F, top, radii, .50, 50, -.8);
            m.round(top.plus(V.UP, -.6), 0, 1);
            for (int j = 0; j < 3; j++) {
                V      out = V.towards(a + m.range(-1.4, 1.4), m.range(.45, 1.4)), at = on(top, radii, out, 1.02);
                boolean ripe = m.variant == 2;
                m.dome(Skin.of(BLOSSOM).colour(ripe ? m.vary(0x20141E, .2, .1) : m.vary(0x787870, .06, .02)), at, out.plus(V.UP, ripe ? .8 : 1.6), m.anyWay(),
                        ripe ? m.range(.16, .22) : m.range(.20, .32), ripe ? .22 : .06, 2);
            }
        }
    }

    /** Mossy crooked stems that show below, and on them heads of leathery whorls with some trusses of pink flowers. */
    private static void rhododendron(Maker m) {
        m.light(.5, .9);
        Skin   bark  = Skin.of(Bark.PEELING).colour(0x74685C).mossy(.9);
        int    heads = 7 + m.variant;
        double begin = m.angle();
        for (int k = 0; k < heads; k++) {
            boolean low = k > 0 && k % 3 == 0;
            double  a = begin + Maker.TURN * k / (heads - 1), size = m.range(.80, 1.05);
            V       top = V.towards(a, 0).times(k == 0 ? .1 : m.range(.7, .95)).plus(V.UP, k == 0 ? 1.7 : low ? .75 : m.range(1.0, 1.4)), radii = new V(.60, .48, .60).times(size);
            stem(m, V.towards(a + m.range(-.7, .7), 0).times(.2), top, .45, .055, bark);
            head(m, Skin.of(WHORL).colour(0x90867A), 0x1E2C1A, top, radii, .43, 63, -.5);
            m.round(top.plus(V.UP, -.4), 0, 1);
            for (int j = 0; j < 1 + m.variant; j++) {
                V out = V.towards(m.angle(), m.range(.2, 1.3)), at = on(top, radii, out, 1.15);
                m.dome(Skin.of(BLOSSOM).colour(m.vary(0x74465A, .14, .06)), at, out.plus(V.UP, .5), m.anyWay(), m.range(.24, .30), .34, 3);
            }
        }
    }

    /** Many jointed canes that stand close at the foot and lean out, feathery above. */
    private static void bamboo(Maker m) {
        m.light(.55, 1.2);
        m.round(new V(0, 1.2, 0), 1.0, .65);
        int    canes = 14 + 2 * m.variant;
        double high  = 1.04 - .10 * m.variant;
        for (int k = 0; k < canes; k++) {
            double a = Maker.GOLDEN * k, s = Math.sqrt((k + .5) / canes), tall = (m.range(3.5, 4.2) - .5 * s) * high;
            Limb   cane = fewer(m.limb(V.towards(a, 0).times(.36 * s).plus(V.UP, -.05), V.towards(a, 1.55 - .06 * s), tall, .034, .007, .11, -.25 - .40 * s), 7);
            m.wood(cane, Skin.plain(m.vary(m.chance(.2) ? 0xB0A050 : 0x7E9440, .12, .06)), 6);
            for (double t = .06 + .02 * (k % 4); t < .58; t += .08) {
                V      joint = cane.point(t), half = cane.direction(t).times(.012);
                double wide = cane.radius(t) * 1.25;
                m.wood(new Limb(new V[] {joint.minus(half), joint.plus(half)}, new double[] {wide, wide}), Skin.plain(0xC0B884), 6);
            }
            for (int j = 0; j < 21; j++) {
                double t = .34 + .66 * (j + m.range(0, 1)) / 21, size = m.range(.50, .72) * (1.1 - .35 * t);
                m.frond(Skin.of(WILLOW).colour(m.vary(0x647446, .16, .05)), cane.point(t), V.towards(Maker.GOLDEN * j + m.range(-.4, .4), m.range(-.1, .7)), V.UP, size, size * .9, m.range(.8, 1.7), .12, 2);
            }
        }
    }

    /** Dull and stiff, in clumps with gaps where the crooked twigs show. */
    private static void oakScrub(Maker m) {
        m.light(.6, .6);
        m.round(new V(0, .5, 0), 1.35, .5);
        Skin wood = Skin.of(Bark.CEDAR).colour(0x847C70).bleached(.25);
        var  tips = m.shrub(new V(0, 0, 0), new Maker.Growth(7 + m.variant / 2, 1.15 - .12 * (m.variant % 2), 1.05, .060, 3, 2, .58, .8, 1.0, .5), wood);
        for (Maker.Tip tip : tips) {
            if (m.chance(.10)) continue;
            for (int k = 0; k < 4; k++) {
                V way = m.astray(tip.way(), 1.25);
                m.frond(Skin.of(OAK).colour(m.vary(0x868480, .14, .05)), tip.at().plus(tip.way(), -m.range(.05, .22)), way, m.anyWay(), m.range(.27, .40), .34, m.range(-.3, .5), .1, 2);
            }
        }
    }

    /** A crown of thick bright leaves that stands on a cage of arching roots, open below. */
    private static void mangrove(Maker m) {
        m.light(.6, 1.0);
        Skin   bark  = Skin.of(Bark.BUTTRESS).colour(0x7C6C5C);
        double begin = m.angle(), apart = m.variant == 2 ? .42 : 0, high = m.variant == 1 ? -.25 : 0;
        int    heads = 6 + m.variant / 2, trunks = apart > 0 ? 2 : 1;
        V      aside = V.towards(begin, 0).times(apart);
        for (int k = 0; k < heads; k++) {
            double a = begin + Maker.TURN * k / (heads - 1), size = m.range(.85, 1.05);
            V      top = V.towards(a, 0).times(k == 0 ? .1 : m.range(.65, .95)).plus(V.UP, high + (k == 0 ? 2.1 : m.range(1.5, 1.95)));
            stem(m, aside.times(k % 2 == 0 ? 1 : -1).plus(V.towards(a, 0), .04).plus(V.UP, .75), top, .45, .05, bark);
            head(m, Skin.of(WHORL).colour(0x988E58), 0x34461F, top, new V(.62, .42, .62).times(size), .50, 58, -.5);
        }
        m.round(new V(0, -.3, 0), 0, 1);
        for (int k = 0; k < trunks; k++) m.wood(m.limb(aside.times(1 - 2 * k).plus(V.UP, .40), V.UP, .75, .085, .06, .2, 0), bark, 8);
        for (int k = 0; k < 17; k++) {
            double a     = Maker.GOLDEN * k, far = m.range(.45, 1.35), from = m.range(.5, 1.15);
            V      trunk = aside.times(k % 2 == 0 ? 1 : -1);
            Limb   root  = arch(trunk.plus(V.towards(a, 0), .04).plus(V.UP, from),
                    trunk.plus(V.towards(a + m.range(-.25, .25), 0), far - .4 * apart).plus(V.UP, -.08), m.range(.034, .05));
            m.wood(root, bark, 6);
            if (far > .8) m.wood(arch(root.point(.45), trunk.plus(V.towards(a + m.range(-.7, .7), 0), far * .62).plus(V.UP, -.08), .026), bark, 4);
        }
    }

    // ---- What several of them have -----------------------------------------

    /** Leaves all over one of the rounded masses that a crown is made of, with a dark heart so that one cannot see through. */
    private static void head(Maker m, Skin leaves, int heart, V middle, V radii, double size, int count, double lowest) {
        m.round(middle.plus(V.UP, -.35 * radii.y()), 1.25 * radii.x(), .4);
        m.lump(Skin.plain(heart), middle, radii.times(.58), .2, 4, -.9, 10);
        m.crown(leaves, middle, radii, size, count, .35, lowest);
    }

    /** Where {@code out} meets the outside of such a mass, or {@code far} times as far from its middle. */
    private static V on(V middle, V radii, V out, double far) {
        return middle.plus(new V(out.x() * radii.x(), out.y() * radii.y(), out.z() * radii.z()), far);
    }

    /** A crooked stem from one point to another. The more {@code rise}, the steeper it leaves the ground; .45 for upright growth. */
    private static void stem(Maker m, V from, V to, double rise, double thick, Skin bark) {
        int      n = 7;
        double   far = to.to(from);
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        V        bend = from.plus(V.UP, rise * far);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            V      p = from.times((1 - t) * (1 - t)).plus(bend, 2 * t * (1 - t)).plus(to, t * t);
            at[i]     = i == 0 || i == n ? p : p.plus(m.anyWay(), .045 * far);
            radius[i] = thick * (1 - .55 * t);
        }
        at[0] = at[0].plus(V.UP, -.08);
        m.wood(new Limb(at, radius), bark, 6);
    }

    /** The same wood in so many pieces, for what is thin. */
    private static Limb fewer(Limb limb, int pieces) {
        V[]      at = new V[pieces + 1];
        double[] radius = new double[pieces + 1];
        for (int i = 0; i <= pieces; i++) {
            at[i]     = limb.point(i / (double) pieces);
            radius[i] = limb.radius(i / (double) pieces);
        }
        return new Limb(at, radius);
    }

    /** A root that goes outward at first and then down. */
    private static Limb arch(V from, V to, double thick) {
        int      n = 6;
        V[]      at = new V[n + 1];
        double[] radius = new double[n + 1];
        V        bend = new V(from.x() + .85 * (to.x() - from.x()), from.y() * 1.02, from.z() + .85 * (to.z() - from.z()));
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            at[i]     = from.times((1 - t) * (1 - t)).plus(bend, 2 * t * (1 - t)).plus(to, t * t);
            radius[i] = thick * (1 - .3 * t);
        }
        return new Limb(at, radius);
    }

    /** A funnel of five petals with its long yellow stamens. {@code size} is metres of its radius. */
    private static void flower(Maker m, V at, V facing, double size, int colour) {
        facing = facing.unit();
        V     right = V.UP.square(facing), up = facing.cross(right);
        int   around = 20;
        V[][] rings = new V[4][around];
        for (int j = 0; j < rings.length; j++) {
            double r = new double[] {.06, .35, .75, 1}[j], out = new double[] {-.45, 0, .22, .12}[j];
            for (int i = 0; i < around; i++) {
                double a = Maker.TURN * i / around, petal = 1 - r * .38 * Math.pow(Math.abs(Math.cos(2.5 * a)), 4);
                rings[j][i] = at.plus(right.times(Math.cos(a)).plus(up, Math.sin(a)), size * r * petal).plus(facing, size * (out + .06 * r * Math.cos(5 * a)));
            }
        }
        m.sheet(rings, at.plus(facing, -2 * size), Skin.plain(colour));
        m.wood(m.limb(at.plus(facing, -.2 * size), facing, .95 * size, .010, .014, .2, .3), Skin.plain(0xE0C060), 4);
    }

    private Bushes() { }
}
