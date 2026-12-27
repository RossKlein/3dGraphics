package Ross.Modules.accent;

import Ross.Modules.accent.Accent.Damp;
import Ross.Modules.accent.Accent.Sort;
import Ross.Modules.accent.Accent.Warmth;
import Ross.Modules.texture.Noise;
import Ross.Modules.texture.Painting;
import Ross.Modules.texture.Strokes;
import Ross.Modules.tree.Foliage;
import Ross.Modules.tree.Limb;
import Ross.Modules.tree.V;

import java.util.List;

import static Ross.Modules.world.terrain.region.Biome.*;

/** Moss in cushions, carpets and on stones, and other covers low on the ground: lichen, seaweed, ice plant. */
final class Mosses {

    // ---- Pictures ----------------------------------------------------------

    private static final Picture TUFT     = new Picture("moss-tuft",           2, .12f, Mosses::tuft);
    private static final Picture PATCH    = new Picture("moss-patch",          1, .30f, Mosses::patch);
    private static final Picture STARS    = new Picture("starmoss-shoots",     1, .14f, Mosses::stars);
    private static final Picture CAPSULES = new Picture("starmoss-capsules",   1, .16f, Mosses::capsules);
    private static final Picture LICHEN   = new Picture("lichen-foam",         1, .22f, Mosses::foam);
    private static final Picture WRACK    = new Picture("seaweed-wrack",       1, .32f, Mosses::wrack);
    private static final Picture FINGERS  = new Picture("iceplant-fingers",    1, .24f, Mosses::fingers);
    private static final Picture FLOWER   = new Picture("iceplant-flower",     1, .08f, Mosses::flower);

    static final List<Picture> PICTURES = List.of(TUFT, PATCH, STARS, CAPSULES, LICHEN, WRACK, FINGERS, FLOWER);

    /** Upright shoots, feathered with tiny leaves, for the edge of a cushion. */
    private static void tuft(Painting p) {
        for (int k = 0; k < 34; k++) {
            float x = .5f * p.metres + p.range(-.27f, .27f) * p.metres, a = Bunch.UP + (.5f - x / p.metres) * 1.2f + p.range(-.2f, .2f);
            shoot(p, x, 0, a, p.range(.45f, .85f) * p.metres, .013f, .0030f, .01f + .0005f * k, p.vary(0x5E8A2E, .2f, .06f), 0xB4CC5A);
        }
    }

    /** One shoot of moss, a stem with pairs of tiny leaves of so many metres. */
    private static void shoot(Painting p, float x, float y, float heading, float length, float leaf, float slim, float z, int colour, int tip) {
        for (float s = 0; s < 1; s += .5f * leaf / length) {
            int c = Painting.mix(colour, tip, s);
            for (int side = -1; side <= 1; side += 2) {
                Strokes.blade(p, x + s * length * Bunch.cos(heading), y + s * length * Bunch.sin(heading), heading + side * .7f, leaf * (1.2f - .6f * s), slim, 0,
                        z, z + .001f, 0, 0, 1, colour, c);
            }
        }
    }

    /** Moss from above: feathery shoots that creep outward over each other, with a winding edge. Grey, so that a skin gives it any colour. */
    private static void patch(Painting p) {
        int count = 560, seed = p.next();
        for (int k = 0; k < count; k++) {
            float s = (k + .5f) / count, a = 2.39996f * k, turn = a / (2 * (float) Math.PI);
            float edge = 1 + .55f * Noise.fbm(turn - Noise.floor(turn), .3f, 6, 3, 2, .5f, seed), r = .33f * p.metres * edge * (float) Math.sqrt(1 - s);
            shoot(p, p.metres / 2 + r * Bunch.cos(a), p.metres / 2 + r * Bunch.sin(a), a + p.range(-.9f, .9f), p.range(.022f, .036f), .0085f, .0024f,
                    .01f + .05f * s + p.range(0, .008f), p.vary(0x848480, .16f, .04f), 0xCCCCC0);
        }
    }

    /** Upright shoots with narrow pointed leaves all round, each with an open star at its top. */
    private static void stars(Painting p) {
        for (int k = 0; k < 13; k++) {
            float x = p.metres * (.5f + .36f * (k * .618f % 1 * 2 - 1)), y = 0, a = Bunch.UP + (.5f - x / p.metres) * .5f, z = .02f + .004f * k;
            float length = p.metres * (.80f - .052f * k);
            int   green = p.vary(0x3E6E2C, .15f, .05f), pale = p.vary(0x7FA544, .14f, .05f);
            Strokes.blade(p, x, y, a, length, .003f, 0, z, z, 0, 0, 0, 0x6A4A28, green);
            for (float s = .1f; s < .95f; s += .06f) {
                for (int side = -1; side <= 1; side += 2) {
                    Strokes.blade(p, x + s * length * Bunch.cos(a), s * length * Bunch.sin(a), a + side * p.range(.55f, 1.05f), .021f, .0034f, side * .5f,
                            z, z + .002f, 0, -.001f, 1, green, Painting.mix(green, pale, s));
                }
            }
            for (int j = 0; j < 15; j++) {
                Strokes.blade(p, x + length * Bunch.cos(a), length * Bunch.sin(a), .42f * j + p.range(-.1f, .1f), p.range(.015f, .021f), .0036f, 0,
                        z + .004f, z + .002f, 0, -.001f, 1, pale, Painting.mix(green, pale, .6f));
            }
        }
    }

    /** Thin red brown stalks, each with a little nodding capsule. */
    private static void capsules(Painting p) {
        for (int k = 0; k < 9; k++) {
            float x = p.metres * (.5f + .045f * (k - 4)), a = Bunch.UP + (4 - k) * .065f + p.range(-.06f, .06f), curve = p.range(-.25f, .25f);
            float length = p.metres * p.range(.58f, .84f), z = .02f + .003f * k, end = a + curve * .4f;
            int   red = p.vary(0x96401E, .12f, .05f);
            Strokes.blade(p, x, 0, a, length, .0030f, curve, z, z, 0, 0, 0, red, 0xB8642E);
            float tx = x + length * Bunch.cos(a), ty = length * Bunch.sin(a), nod = end + (curve < 0 ? -1 : 1) * p.range(.3f, .9f);
            Strokes.blade(p, tx, ty, nod, .017f, .0085f, 0, z + .003f, z + .003f, 0, 0, .3f, p.vary(0xB07430, .1f, .05f), 0x7A3E1C);
            Strokes.blade(p, tx + .016f * Bunch.cos(nod), ty + .016f * Bunch.sin(nod), nod, .006f, .004f, 0, z + .004f, z + .004f, 0, 0, 1, 0xD8B070, 0xD8B070);
        }
    }

    /** Lichen from above: a foam of little antlers. Pale grey, so that a skin gives it any colour. */
    private static void foam(Painting p) {
        Bunch.round(p, 210, .046f, (q, x, y, heading, z, s) -> antler(q, x, y, heading, q.range(.009f, .019f), .0036f, z, 3, q.vary(0x747670, .12f, .03f)));
    }

    private static void antler(Painting p, float x, float y, float heading, float length, float thick, float z, int forks, int colour) {
        int tip = Painting.mix(colour, 0xE6E8DE, .32f);
        Strokes.blade(p, x, y, heading, length, thick, p.range(-.5f, .5f), z, z + .004f, 0, 0, 0, colour, tip);
        if (forks == 0) return;
        for (int side = -1; side <= 1; side += 2) {
            antler(p, x + length * Bunch.cos(heading), y + length * Bunch.sin(heading), heading + side * p.range(.35f, .85f), length * .74f, thick * .86f, z + .004f, forks - 1, tip);
        }
    }

    /** Brown ribbons that fork again and again, with bubbles of air in them. */
    private static void wrack(Painting p) {
        for (int k = 0; k < 7; k++) {
            float lean = (k * 3 % 7 - 3) / 3f;
            ribbon(p, p.metres * (.5f + .05f * lean), 0, Bunch.UP - .42f * lean, p.range(.068f, .082f), .02f + .012f * k, 4, p.vary(0x5C4C24, .20f, .06f));
        }
    }

    private static void ribbon(Painting p, float x, float y, float heading, float length, float z, int forks, int colour) {
        float curve = p.range(-.35f, .35f), wide = .0125f + .001f * forks;
        int   tip = Painting.mix(colour, 0x92803C, forks == 0 ? .6f : .12f);
        Strokes.blade(p, x, y, heading, length, wide, curve, z, z + .002f, .002f, -.001f, 0, colour, tip);
        Strokes.blade(p, x, y, heading, length, .0026f, curve, z + .003f, z + .005f, .002f, 0, 0, 0x4A3A18, colour);
        float ex = x + length * Bunch.cos(heading), ey = y + length * Bunch.sin(heading);
        if (forks < 4 && p.chance(.35)) {
            float r = p.range(.006f, .009f), bx = x + .55f * length * Bunch.cos(heading), by = y + .55f * length * Bunch.sin(heading);
            for (int side = -1; side <= 1; side += 2) {
                p.around(bx - side * .006f * Bunch.sin(heading), by + side * .006f * Bunch.cos(heading), r, (i, dx, dy) -> {
                    float round = (float) Math.sqrt(Math.max(0, 1 - (dx * dx + dy * dy) / (r * r)));
                    p.put(i, z + .005f + r * round, Painting.mix(colour, 0xA08C48, .2f + .5f * round));
                });
            }
        }
        if (forks == 0) return;
        for (int side = -1; side <= 1; side += 2) {
            ribbon(p, ex, ey, heading + side * p.range(.22f, .50f), length * p.range(.70f, .84f), z + .002f, forks - 1, tip);
        }
    }

    /** Thick three-edged leaves from above, pointing outward, with red tips and edges. */
    private static void fingers(Painting p) {
        Bunch.round(p, 48, .072f, (q, x, y, heading, z, s) -> {
            int green = q.vary(0x54803E, .14f, .05f), tip = q.chance(.3) ? q.vary(0xA4483C, .1f, .05f) : q.vary(0x86AA58, .1f, .05f);
            Strokes.blade(q, x, y, heading, q.range(.055f, .075f), .0195f, q.range(-.5f, .5f), z, z + .008f, .003f, -.016f, .7f, green, tip);
        });
    }

    /** Many thin petals in two rings round a yellow heart. Almost white, so that a skin gives it any colour. */
    private static void flower(Painting p) {
        float m = p.metres / 2;
        for (int k = 0; k < 58; k++) {
            boolean inner = k >= 32;
            Strokes.blade(p, m, m, k * 2.39996f, m * (inner ? .68f : .92f), .0052f, p.range(-.2f, .2f), inner ? .006f : .002f, inner ? .012f : .006f, .002f, 0, .7f,
                    0xF0E4C8, p.vary(0xE2DADC, .06f, .03f));
        }
        for (int k = 0; k < 44; k++) {
            float r = .30f * m * (float) Math.sqrt(k / 44f), a = 2.39996f * k;
            Strokes.blade(p, m + r * Bunch.cos(a), m + r * Bunch.sin(a), a, .004f, .0026f, 0, .016f, .018f, 0, 0, 0, 0xE0B030, 0xF4DC60);
        }
    }

    // ---- What they are made of ---------------------------------------------

    /** One of the grey pictures in a colour of its own. */
    private static Skin tinted(Picture grey, int colour) { return Skin.of(grey).colour(Foliage.shade(colour, grey == PATCH ? .66f : .54f)); }

    /** Low and open to the sky, as all of these are. */
    private static void open(Maker m) {
        m.light(.85, .08);
        m.round(new V(0, -.7, 0), 0, 1);
    }

    /** A strip along a winding path, {@code half} its width at each point. */
    private record Band(V[] at, double[] half, double high) {

        /** @param across -1 to 1, from one edge to the other */
        V point(double along, double across, double up) {
            int    i = Math.min(at.length - 2, (int) (along * (at.length - 1)));
            double t = along * (at.length - 1) - i, h = half[i] + (half[i + 1] - half[i]) * t;
            return at[i].plus(at[i + 1].minus(at[i]), t).plus(side(i), across * h).plus(V.UP, up);
        }

        V side(int i) { return at[Math.min(at.length - 1, i + 1)].minus(at[Math.max(0, i - 1)]).cross(V.UP).unit(); }
    }

    /**
     * Lays a band of moss that is thin at its edges.
     *
     * @param curl radians that it turns along its length, besides its winding
     */
    private static Band band(Maker m, Skin skin, V from, double heading, double length, double curl, double wide, double high) {
        int      n = 12;
        V[]      at = new V[n];
        double[] half = new double[n];
        double   drift = 0, step = length / (n - 1);
        V        now = from;
        for (int i = 0; i < n; i++) {
            at[i]   = now;
            half[i] = wide / 2 * Math.sqrt(Math.sin(Math.PI * (i + .25) / (n - .5))) * m.range(.6, 1.35);
            drift   = .5 * drift + m.range(-.24, .24);
            heading += drift + curl / (n - 1);
            now     = now.plus(V.towards(heading, 0), step);
        }
        Band       band  = new Band(at, half, high);
        double[]   share = {1, .8, .42, 0}, tall = {0, .42, .9, 1};
        V[][]      rings = new V[share.length][2 * n];
        for (int k = 0; k < 2 * n; k++) {
            int    i = k < n ? k : 2 * n - 1 - k;
            double out = m.range(.8, 1.25);
            for (int j = 0; j < share.length; j++) {
                double up = j == 0 ? -.012 : j == 3 ? high : high * tall[j] * m.range(.7, 1.3);
                rings[j][k] = at[i].plus(band.side(i), (k < n ? 1 : -1) * share[j] * half[i] * out).plus(V.UP, up);
            }
        }
        m.sheet(rings, at[n / 2].plus(V.UP, -3 * length), skin);
        return band;
    }

    /** Pieces of a picture along both edges of a band, which break them up. */
    private static void fringe(Maker m, Band band, Skin skin, int count, double size, double bulge) {
        for (int k = 0; k < count; k++) {
            double along = (k + m.range(0, 1)) / count, side = k % 2 == 0 ? 1 : -1;
            int    i = (int) (along * (band.at.length - 1));
            V      facing = V.UP.plus(band.side(i), side * m.range(0, .3));
            piece(m, skin, band.point(along, side * m.range(.7, 1.1), .35 * band.high + .006), m.astray(facing, .15), size, bulge);
        }
    }

    private static void piece(Maker m, Skin skin, V at, V facing, double size, double bulge) {
        m.dome(skin.colour(m.vary(skin.colour(), .15, .05)), at, facing, m.anyWay(), size * m.range(.7, 1.25), bulge, 2);
    }

    /** Small shoots that stand along both edges of a band. */
    private static void shoots(Maker m, Band band, Skin skin, int count) {
        for (int k = 0; k < count; k++) {
            double side = k % 2 == 0 ? 1 : -1, along = m.range(0, 1);
            V      out = band.side((int) (along * (band.at.length - 1))).times(side);
            shoots(m, skin, band.point(along, side * m.range(.6, 1), .2 * band.high), out, m.range(.07, .12));
        }
    }

    private static void shoots(Maker m, Skin skin, V foot, V out, double size) {
        m.frond(skin.colour(m.vary(skin.colour(), .15, .05)), foot, m.astray(out.unit().plus(V.UP, m.range(.7, 1.6)), .4), V.UP, size, size * 1.2, .5, .06, 2);
    }

    /**
     * A soft swelling with a winding edge.
     *
     * @return its surface in rings, the lowest first and its top last
     */
    private static V[][] mound(Maker m, Skin skin, V centre, double radius, double high, double ragged, int around) {
        double[] share = {1, .90, .66, .34, 0}, tall = {0, .34, .74, .95, 1};
        int      seed = m.count(0, 1 << 20);
        V[][]    rings = new V[share.length][around];
        for (int i = 0; i < around; i++) {
            double turn = i / (double) around, edge = 1 + 1.6 * ragged * Noise.fbm((float) turn, .37f, 4, 7, 2, .5f, seed);
            V      out = V.towards(Maker.TURN * turn, 0);
            for (int j = 0; j < share.length; j++) {
                rings[j][i] = centre.plus(out, radius * edge * share[j]).plus(V.UP, j == 0 ? -.012 : high * tall[j] * (j == 4 ? 1 : m.range(.9, 1.1)));
            }
        }
        m.sheet(rings, centre.plus(V.UP, -radius), skin);
        return rings;
    }

    /** Pieces of a picture all over a mound but for its rim, {@code over} metres above it. */
    private static void clothe(Maker m, V[][] mound, Skin skin, int count, double size, double bulge, double over) {
        V      below = mound[4][0].plus(V.UP, -1.6 * Math.max(.05, mound[4][0].y()) - .1);
        double begin = m.range(0, 1);
        for (int k = 0; k < count; k++) {
            V at = mound[1 + k % 3][(int) ((begin + .618 * k) % 1 * mound[0].length)];
            V facing = at.minus(below).unit();
            piece(m, skin, at.plus(facing, over), m.astray(facing, .2), size, bulge);
        }
    }

    /** A stone, half in the ground: what a few planes leave of an egg. */
    private record Stone(V centre, V radii, V[] faces, double[] far) {

        static Stone of(Maker m, V at, double size) {
            int      n = 10;
            V[]      faces = new V[n];
            double[] far = new double[n];
            for (int k = 0; k < n; k++) {
                double y = 1 - 1.5 * (k + .5) / n;
                faces[k] = m.astray(V.towards(Maker.GOLDEN * k + m.range(-.3, .3), Math.asin(y)), .35);
                far[k]   = m.range(.60, .95);
            }
            V radii = new V(size * m.range(.85, 1.2), size * m.range(.65, .95), size * m.range(.7, 1.0));
            return new Stone(at.plus(V.UP, .12 * size), radii, faces, far);
        }

        /** @param over metres above its surface */
        V at(V way, double over) {
            double r = 1.12;
            for (int k = 0; k < faces.length; k++) {
                double toward = way.dot(faces[k]);
                if (toward > .1) r = Math.min(r, far[k] / toward);
            }
            return centre.plus(new V(way.x() * radii.x(), way.y() * radii.y(), way.z() * radii.z()), r).plus(way, over);
        }

        V normal(V way) {
            V right = V.UP.square(way), up = way.cross(right), p = at(way, 0);
            V n = at(way.plus(right, .12).unit(), 0).minus(p).cross(at(way.plus(up, .12).unit(), 0).minus(p)).unit();
            return n.dot(way) < 0 ? n.times(-1) : n;
        }

        void lay(Maker m, int colour, int around) {
            int   rows = around / 2;
            V[][] rings = new V[rows + 1][around];
            for (int j = 0; j <= rows; j++) {
                double up = -.45 + (Math.PI / 2 + .45) * j / rows;
                for (int i = 0; i < around; i++) rings[j][i] = at(V.towards(Maker.TURN * (i + .5 * (j % 2)) / around, up), 0);
            }
            m.sheet(rings, centre, Skin.plain(colour).rough(.55));
        }

        /** A cover of moss that follows it, thickest in its middle. {@code wide} is radians from there to its edge, about. */
        void cover(Maker m, Skin skin, V middle, double wide, double thick, int around) {
            double[] share = {1, .88, .6, .3, 0}, tall = {-.15, .55, .92, 1.05, 1};
            int      seed = m.count(0, 1 << 20);
            V        right = V.UP.square(middle), ahead = middle.cross(right);
            V[][]    rings = new V[share.length][around];
            for (int i = 0; i < around; i++) {
                double turn = i / (double) around, edge = wide * (1 + 1.1 * Noise.fbm((float) turn, .4f, 5, 7, 2, .5f, seed));
                V      out = right.times(Math.cos(Maker.TURN * turn)).plus(ahead, Math.sin(Maker.TURN * turn));
                for (int j = 0; j < share.length; j++) {
                    double off = edge * share[j];
                    rings[j][i] = at(middle.times(Math.cos(off)).plus(out, Math.sin(off)).unit(), thick * tall[j]);
                }
            }
            m.sheet(rings, centre, skin);
            for (int k = 0; k < around; k++) {
                V rim = rings[m.count(0, 1)][k], facing = rim.minus(centre).unit();
                if (rim.y() > .01) piece(m, tinted(PATCH, skin.colour()), rim.plus(facing, .004), facing, .55 * radii.x(), .16);
            }
        }
    }

    // ---- The mosses --------------------------------------------------------

    static final List<Accent> ALL = List.of(
            Accent.of("Cushion moss",             Sort.MOSS, Damp.WET, Warmth.ANY,  1.6, .25, Mosses::cushions,      DENSE_JUNGLE, SWAMP_FOREST, CLOUD_FOREST, LIGHT_CANOPY),
            Accent.of("Moss carpet",              Sort.MOSS, Damp.WET, Warmth.ANY,  2.6, .12, Mosses::carpet,        LIGHT_CANOPY, DENSE_JUNGLE, CLOUD_FOREST, SWAMP_FOREST),
            Accent.of("Mossy stones",             Sort.MOSS, Damp.ANY, Warmth.ANY,  1.8, .5,  Mosses::mossyStones,   CLOUD_FOREST, DENSE_JUNGLE, SWAMP_FOREST, LIGHT_CANOPY, CLEARING),
            Accent.of("Star moss with capsules",  Sort.MOSS, Damp.WET, Warmth.COOL, .9,  .15, Mosses::starMoss,      CLOUD_FOREST, LIGHT_CANOPY, SWAMP_FOREST),
            Accent.of("Peat moss hummock",        Sort.MOSS, Damp.WET, Warmth.COOL, 1.6, .35, Mosses::peatMoss,      SWAMP_FOREST, CLOUD_FOREST),
            Accent.of("Reindeer lichen",          Sort.MOSS, Damp.DRY, Warmth.COOL, 1.2, .15, Mosses::reindeer,      CLOUD_FOREST, GRASSLAND, COAST_GRASS, LIGHT_CANOPY),
            Accent.of("Lichened stones",          Sort.MOSS, Damp.DRY, Warmth.ANY,  1.5, .4,  Mosses::lichenStones,  ROCKY_BEACH, DRY_SCRUB, COAST_GRASS, CLOUD_FOREST).sand(Accent.OnSand.ON_GRAVEL),
            Accent.of("Withered moss",            Sort.MOSS, Damp.DRY, Warmth.ANY,  1.6, .10, Mosses::withered,      LIGHT_CANOPY, DENSE_JUNGLE, CLEARING, SWAMP_FOREST),
            Accent.of("Seaweed line",             Sort.MOSS, Damp.WET, Warmth.ANY,  2.4, .15, Mosses::seaweed,       SAND, ROCKY_BEACH).only(Accent.Place.STRAND),
            Accent.of("Ice plant",                Sort.MOSS, Damp.ANY, Warmth.HOT,  2.0, .2,  Mosses::icePlant,      SAND, ROCKY_BEACH, COAST_GRASS));

    /** A thin mat with rounded cushions of several sizes on it, and a few that stand by themselves. */
    private static void cushions(Maker m) {
        open(m);
        int    green = m.pick(0x55762A, 0x64852E, 0x4A6E30), many = 6 + 3 * m.variant;
        Skin   tufts = Skin.of(TUFT), edge = tinted(PATCH, green);
        V[][]  mat = mound(m, Skin.moss(m.vary(green, .08, .03)), new V(0, 0, 0), .56, .045, .45, 24);
        for (V rim : mat[0]) {
            V out = new V(rim.x(), 0, rim.z());
            piece(m, edge, out.times(m.range(.92, 1.04)).plus(V.UP, .012), m.astray(V.UP, .2), .25, .05);
            if (m.chance(.7)) shoots(m, tufts, out.times(m.range(.9, 1.0)), out, m.range(.08, .13));
        }
        for (int k = 0; k < many + 4; k++) {
            boolean apart = k >= many;
            double  r = apart ? m.range(.68, .80) : m.range(0, .46), a = Maker.GOLDEN * k + m.range(0, .5), size = apart ? m.range(.05, .09) : m.range(.10, .28 - .03 * m.variant) * (1.1 - r);
            V       at = new V(r * Math.cos(a), 0, r * Math.sin(a));
            V[][]   cushion = mound(m, Skin.moss(m.vary(green, .16, .05)), at, size, size * m.range(.75, 1.05), .16, 10);
            clothe(m, cushion, edge, apart ? 2 : 3, size * 1.2, .2, .006);
            for (int j = 0; j < 5; j++) {
                V out = V.towards(m.angle(), 0);
                shoots(m, tufts, at.plus(out, size * .92), out, m.range(.06, .10));
            }
        }
    }

    /** Wide thin moss that winds over the ground and leaves some of it bare. */
    private static void carpet(Maker m) {
        spread(m, 2.35, .07, .05, Skin.of(TUFT), 0x6A8E30, 0x456A2C, 0x88A03C);
    }

    /** The same after a drought: thin, straw and olive brown, its pieces curled up, with dead leaves on it. */
    private static void withered(Maker m) {
        spread(m, 1.45, .024, -.10, Skin.of(TUFT).withered(.6).colour(0xA08070), 0xA08A4C, 0x7C7038, 0xB89E5E);
        for (int k = 0; k < 7 + 2 * m.variant; k++) {
            double r = .55 * Math.sqrt(m.range(0, 1)), a = m.angle();
            deadLeaf(m, new V(r * Math.cos(a), m.range(.028, .045), r * Math.sin(a)), m.range(.10, .17), m.pick(0x7A4A26, 0x94602E, 0x5E3C22, 0xA87A3E));
        }
    }

    /**
     * Bands and islands of moss: one that winds with an arm to either side, a ring that is not closed, or one with both arms at the same side.
     *
     * @param size    metres across all of it
     * @param tufts   what stands at the edges
     * @param bulge   how far the rims of the loose pieces hang, or stand up if negative
     * @param colours of the bands in turn
     */
    private static void spread(Maker m, double size, double high, double bulge, Skin tufts, int... colours) {
        open(m);
        double[]   first = switch (m.variant) {   // x and z, heading, length, curl and width
            case 0  -> new double[] {-.44, .04, -.6, 1.05, 1.0, .20};
            case 1  -> new double[] {.36, 0, 1.6, 1.62, 4.6, .15};
            default -> new double[] {-.46, -.20, .1, 1.0, .5, .16};
        };
        double[][] arms = switch (m.variant) {    // where along the first and to which side, length, curl and width
            case 0  -> new double[][] {{.30, 1, .42, .6, .17}, {.68, -1, .46, -.7, .18}};
            case 1  -> new double[][] {{.55, -1, .30, .5, .14}, {.22, 1, .22, 0, .11}};
            default -> new double[][] {{.22, 1, .62, -1.0, .16}, {.80, 1, .34, .9, .12}};
        };
        Band main = null;
        for (int k = 0; k <= arms.length; k++) {
            int    colour = m.vary(colours[k % colours.length], .06, .03), more;
            double tall = high * m.range(.8, 1.1);
            Band   band;
            if (k == 0) {
                main = band = band(m, Skin.moss(colour), new V(first[0] * size, 0, first[1] * size), first[2], first[3] * size, first[4], first[5] * size, tall);
                more = (int) (first[3] * 48);
            } else {
                double[] arm = arms[k - 1];
                V        out = main.side((int) (arm[0] * (main.at.length - 1))).times(arm[1]);
                band = band(m, Skin.moss(colour), main.point(arm[0], 0, 0), Math.atan2(out.z(), out.x()), arm[2] * size, arm[3], arm[4] * size, tall);
                more = (int) (arm[2] * 48);
            }
            fringe(m, band, tinted(PATCH, colour), more, .11 * size, bulge);
            for (int j = 0; j < more / 2; j++) {
                piece(m, tinted(PATCH, Painting.mix(colour, m.pick(colours), .45f)), band.point(m.range(.05, .95), m.range(-.55, .55), band.high * 1.02 + .006),
                        m.astray(V.UP, .15), .10 * size, bulge);
            }
            shoots(m, band, tufts, more * 2 / 3);
        }
        for (int k = 0; k < 6; k++) {
            double a = k * Maker.GOLDEN + m.range(0, .6), r = size * m.range(.30, .46), wide = m.range(.02, .045) * size;
            int    colour = m.vary(m.pick(colours), .08, .03);
            V      at = new V(r * Math.cos(a), 0, r * Math.sin(a));
            mound(m, Skin.moss(colour), at, wide, high * .6, .3, 8);
            for (int j = 0; j < 4; j++) {
                piece(m, tinted(PATCH, colour), at.plus(V.towards(m.angle(), 0), wide * m.range(.2, 1.2)).plus(V.UP, .018 + .003 * j), m.astray(V.UP, .2), wide * m.range(1.6, 3), bulge);
            }
        }
    }

    /** A dry leaf that has curled along its middle. */
    private static void deadLeaf(Maker m, V at, double length, int colour) {
        double   turn = m.angle(), curl = m.range(.25, .6), bend = m.range(-.15, .25);
        V        way = V.towards(turn, m.range(-.15, .2)), side = way.cross(V.UP).unit().plus(V.UP, m.range(-.35, .35)).unit(), up = side.cross(way);
        double[] along = {-.5, -.22, .08, .32, .5}, half = {.02, .24, .27, .15, .01};
        V[][]    rings = new V[2][8];
        for (int i = 0; i < 8; i++) {
            int    k = i < 5 ? i : 8 - i;
            double x = (i < 5 ? 1 : -1) * half[k] * length;
            V      rib = at.plus(way, along[k] * length).plus(up, bend * length * 4 * along[k] * along[k]);
            rings[0][i] = rib.plus(side, x).plus(up, Math.abs(x) * curl);
            rings[1][i] = rib;
        }
        m.sheet(rings, at.plus(V.UP, -5), Skin.plain(m.vary(colour, .12, .04)));
    }

    /** Grey stones of some angles sunk into the ground, with moss over their tops that comes down to a mossy foot. */
    private static void mossyStones(Maker m) {
        open(m);
        int        green = m.pick(0x5E7E2C, 0x55762A, 0x6C8A32);
        double[][] places = switch (m.variant) {   // x, z and size
            case 0  -> new double[][] {{-.22, -.05, .50}, {.42, .20, .30}, {.12, .50, .17}};
            case 1  -> new double[][] {{-.44, .12, .35}, {.16, -.18, .42}, {.55, .22, .24}, {-.06, .46, .15}};
            default -> new double[][] {{.10, .02, .54}, {-.55, .28, .22}, {-.42, -.36, .15}};
        };
        for (double[] p : places) {
            V     at = new V(p[0], 0, p[1]);
            Stone stone = Stone.of(m, at, p[2]);
            int   colour = m.vary(green, .12, .04), around = p[2] > .28 ? 16 : 10;
            V[][] foot = mound(m, Skin.moss(m.vary(green, .12, .04)), at, p[2] * 1.12, .05, .35, 14);
            for (V rim : foot[0]) piece(m, tinted(PATCH, colour), at.plus(rim.minus(at), m.range(.92, 1.04)).plus(V.UP, .016), m.astray(V.UP, .2), .20 + .24 * p[2], .05);
            stone.lay(m, m.vary(0x86857C, .08, .02), around);
            V top = m.astray(V.UP, .7);
            stone.cover(m, Skin.moss(colour), top, m.range(.75, .95), .05 + .06 * p[2], around - 2);
            if (p[2] > .28) stone.cover(m, Skin.moss(m.vary(green, .18, .05)), V.towards(m.angle(), .45), .40, .045, 12);
            for (int k = 0; k < 4; k++) {
                V out = V.towards(m.angle(), 0);
                shoots(m, Skin.of(TUFT), at.plus(out, p[2] * 1.12), out, m.range(.09, .15));
                V high = m.astray(top, .7);
                shoots(m, Skin.of(TUFT), stone.at(high, .02), high, m.range(.08, .13));
            }
        }
    }

    /** Upright starry shoots as dense as a brush, over them red stalks with capsules. */
    private static void starMoss(Maker m) {
        open(m);
        int[]      stalks = {26, 58, 40};
        double[][] places = switch (m.variant) {   // x, z and radius
            case 0  -> new double[][] {{0, 0, .34}, {.27, .16, .15}};
            case 1  -> new double[][] {{-.13, .03, .26}, {.18, -.08, .23}, {.10, .26, .11}};
            default -> new double[][] {{-.20, -.08, .20}, {.12, .10, .23}, {.27, -.18, .12}, {-.12, .24, .11}};
        };
        double all = 0;
        for (double[] p : places) all += p[2] * p[2];
        for (double[] p : places) {
            V   at = new V(p[0], 0, p[1]);
            int count = (int) (240 * p[2] * p[2] / all), high = (int) (stalks[m.variant] * p[2] * p[2] / all);
            mound(m, Skin.moss(0x4A7030), at, p[2] * .76, .045, .25, 14);
            for (int k = 0; k < count; k++) {
                double r = Math.sqrt((k + .5) / count), a = Maker.GOLDEN * k + m.range(-.2, .2);
                V      out = V.towards(a, 0), foot = at.plus(out, p[2] * r).plus(V.UP, .045 * (1 - r * r));
                double size = m.range(.075, .105);
                Skin   stars = Skin.of(STARS).colour(m.vary(0x78706C, .16, .05));
                if (k % 3 == 0) m.dome(stars, foot.plus(V.UP, .055 - .030 * r * r), m.astray(V.UP.plus(out, .7 * r * r), .5), m.anyWay(), size * 1.2, .12, 2);
                else m.frond(stars, foot, m.astray(V.UP.plus(out, .2 + .9 * r * r), .5), m.anyWay(), size, size * 1.1, .3, .05, 2);
            }
            for (int k = 0; k < high; k++) {
                double r = .85 * Math.sqrt((k + .5) / high), a = Maker.GOLDEN * k + m.range(0, 1), size = m.range(.11, .145);
                V      out = V.towards(a, 0);
                m.frond(Skin.of(CAPSULES).colour(m.vary(0x808080, .12, .05)), at.plus(out, p[2] * r).plus(V.UP, .035), V.UP.plus(out, .35 * r).plus(m.anyWay(), .12), m.anyWay(),
                        size, size, .1, .05, 1);
            }
        }
    }

    /** Mounds that swell into each other, pale green where they are wet and wine red where they stand highest. */
    private static void peatMoss(Maker m) {
        open(m);
        int[]  colours = {0x93A654, 0xAAA45E, 0xB47C62, 0x9C504C, 0x7A343C};
        int    many = 6 + m.variant, pieces = (2900 / many - 112) / 8;
        double tallest = .32 - .05 * m.variant;
        for (int k = 0; k < many; k++) {
            double r = k == 0 ? .08 : .56 * Math.sqrt((k + .2) / many), a = Maker.GOLDEN * k + m.variant, size = m.range(.28, .42) * (1.15 - .6 * r);
            double high = k == 0 ? tallest : m.range(.13, .25) * (1.25 - r), red = Math.min(4, high * 13 + m.range(-.5, .8));
            V[][]  mound = mound(m, Skin.moss(between(colours, red - .5)), new V(r * Math.cos(a), 0, r * Math.sin(a)), size, high, .22, 14);
            V      below = mound[4][0].plus(V.UP, -2 * high);
            for (int i = 0; i < pieces; i++) {
                int ring = i < 9 ? 0 : i == 9 ? 4 : 1 + i % 3;
                V   at = mound[ring][i < 9 ? i * 14 / 9 : (int) (.618 * i % 1 * 14)], facing = ring == 0 ? V.UP : at.minus(below).unit();
                piece(m, tinted(PATCH, between(colours, red * (.25 + .19 * ring) + m.range(-.4, .4))), at.plus(facing, ring == 0 ? .018 : .017), m.astray(facing, .2),
                        .20, ring == 0 ? .04 : .11);
            }
        }
    }

    /** What lies between two neighbours of a row of colours. */
    private static int between(int[] colours, double at) {
        double in = Math.max(0, Math.min(colours.length - 1.001, at));
        return Painting.mix(colours[(int) in], colours[(int) in + 1], (float) (in - (int) in));
    }

    /** Foamy cushions, pale grey green, close to each other with a few apart. */
    private static void reindeer(Maker m) {
        open(m);
        int many = 12 + 2 * m.variant;
        for (int k = 0; k < many; k++) {
            double r = .47 * Math.sqrt((k + .3) / many), a = Maker.GOLDEN * k + 2 * m.variant, size = m.range(.07, .19) * (1.15 - .6 * r);
            int    colour = m.vary(m.pick(0xBCC092, 0xC8C8A4, 0xAEB686), .07, .03);
            V      at = new V(r * Math.cos(a), 0, r * Math.sin(a));
            V[][]  cushion = mound(m, Skin.plain(Foliage.shade(colour, .74f)), at, size * .80, size * .66, .2, 8);
            clothe(m, cushion, tinted(LICHEN, colour), 11, size, .15, .016);
            for (int i = 0; i < 4; i++) piece(m, tinted(LICHEN, colour), cushion[0][2 * i].plus(V.UP, .03), V.UP.plus(cushion[0][2 * i].minus(at).unit(), .5), size * .8, .08);
        }
    }

    /** Bare stones with crusts of lichen in orange, sulphur yellow and pale grey. */
    private static void lichenStones(Maker m) {
        open(m);
        double[][] places = switch (m.variant) {
            case 0  -> new double[][] {{-.14, 0, .47}, {.52, .24, .25}, {.20, .54, .14}};
            case 1  -> new double[][] {{-.42, .05, .36}, {.24, -.14, .42}, {.48, .40, .20}, {-.12, .48, .13}};
            default -> new double[][] {{.24, .02, .47}, {-.44, -.14, .33}, {-.28, .40, .22}, {.62, .40, .12}};
        };
        for (double[] p : places) {
            Stone stone = Stone.of(m, new V(p[0], 0, p[1]), p[2]);
            stone.lay(m, m.vary(m.pick(0x7E7A72, 0x8C8478, 0x6E6C68), .06, .02), p[2] > .25 ? 18 : 12);
            int spots = (int) (5 + 14 * p[2]);
            for (int k = 0; k < spots; k++) {
                V   middle = V.towards(Maker.GOLDEN * k + m.range(-.5, .5), m.range(.1, 1.4));
                int colour = m.pick(0xC8782A, 0xC8782A, 0xB4AA48, 0xB0B4A4, 0xB0B4A4, 0x949C8C), count = m.count(2, 7);
                for (int j = 0; j < count; j++) {
                    V way = m.astray(middle, j == 0 ? 0 : .45);
                    if (stone.at(way, 0).y() < 0) continue;
                    m.dome(tinted(LICHEN, m.vary(colour, .1, .04)), stone.at(way, .008 + .001 * j), stone.normal(way), m.anyWay(),
                            m.range(.10, .16) * (.7 + p[2]) * (j == 0 ? 1.7 : m.range(.35, 1)), j == 0 ? .04 : 0, j == 0 ? 3 : 1);
                }
            }
        }
    }

    /** What the last high water left: a line of brown wrack in heaps and strands, some sea lettuce, a few shells. */
    private static void seaweed(Maker m) {
        open(m);
        double[] curl = {.5, -.8, 1.0};
        Band     line = band(m, Skin.plain(0x3E3018), new V(-1.02, 0, -.12 * curl[m.variant]), -curl[m.variant] / 2, 2.05, curl[m.variant], .22, .05);
        int      heaps = 3 + m.variant;
        for (int k = 0; k < 160; k++) {
            boolean heap = m.chance(.6), strand = m.chance(.45);
            double  along = heap ? (m.count(1, heaps) - .5 + m.range(-.3, .3)) / heaps : m.range(0, 1), size = strand ? m.range(.30, .50) : m.range(.14, .26);
            V       foot = line.point(along, m.range(-1.1, 1.1), heap ? m.range(.03, .085) : .03);
            V       ahead = line.side((int) (along * 11)).cross(V.UP), way = strand ? m.astray(ahead.times(m.chance(.5) ? 1 : -1), .8) : V.towards(m.angle(), 0);
            m.frond(Skin.of(WRACK).colour(m.vary(m.pick(0x808080, 0x707458, 0x745C50, 0x5C5450), .2, .04)), foot,
                    new V(way.x(), heap ? m.range(-.05, .45) : .05, way.z()), V.UP.plus(m.anyWay(), .4), size, strand ? size * .36 : size, heap ? .7 : .25, .10, 2);
        }
        for (int k = 0; k < 6; k++) {
            V out = line.side(2 * k).times(k % 2 == 0 ? 1 : -1), ahead = line.side(2 * k).cross(V.UP);
            Limb lace = m.limb(line.point(k / 6.0 + .08, 0, 0), ahead.plus(out, m.range(.3, 1)), m.range(.5, .8), .011, .006, 1.8, 0);
            V[]  at   = lace.at();
            for (int i = 0; i < at.length; i++) at[i] = new V(at[i].x(), .012 + .09 * Math.pow(1 - i / (at.length - 1.0), 2), at[i].z());
            m.wood(lace, Skin.plain(m.vary(m.pick(0x6A5426, 0x5A5A2A, 0x7A5430), .12, .04)), 4);
            m.flat(Skin.of(WRACK).colour(m.vary(0x747060, .15, .04)), line.point(k / 6.0 + .08, k % 2 == 0 ? m.range(1.6, 2.6) : -m.range(1.6, 2.6), .012), m.angle(), m.range(.16, .26));
        }
        for (int k = 0; k < 8; k++) lettuce(m, line.point((k + m.range(.1, .9)) / 8, m.range(-1.2, 1.2), .05), m.range(.05, .10));
        for (int k = 0; k < 5; k++) shell(m, line.point(m.range(.05, .95), (k % 2 == 0 ? 1 : -1) * m.range(1.8, 2.8), 0), m.range(.04, .065));
        for (int k = 0; k < 7; k++) {
            m.lump(Skin.plain(m.vary(0x94803A, .15, .05)), line.point(m.range(.05, .95), m.range(-1.1, 1.1), .08), new V(.018, .018, .024), .05, 2, -.8, 6);
        }
    }

    /** A thin bright green leaf with a ruffled edge. */
    private static void lettuce(Maker m, V at, double size) {
        double[] share = {1, .6, 0};
        double   begin = m.angle();
        V[][]    rings = new V[3][14];
        for (int i = 0; i < 14; i++) {
            double far = size * m.range(.75, 1.2);
            for (int j = 0; j < 3; j++) {
                double wave = j == 2 ? .15 : share[j] * (i % 2 == 0 ? .40 : -.10) * m.range(.6, 1.2);
                rings[j][i] = at.plus(V.towards(begin + Maker.TURN * i / 14, 0), far * share[j]).plus(V.UP, wave * size + .02);
            }
        }
        m.sheet(rings, at.plus(V.UP, -3), Skin.plain(m.vary(0x6C9838, .14, .05)));
    }

    /** One half of a cockle, its hollow side down. */
    private static void shell(Maker m, V at, double size) {
        double[] share = {1, .62, 0}, up = {0, .42, .30};
        double   begin = m.angle();
        V        hinge = at.plus(V.towards(begin, 0), -size * .8);
        V[][]    rings = new V[3][12];
        for (int i = 0; i < 12; i++) {
            double a = Maker.TURN * i / 12;
            V      rim = at.plus(V.towards(begin + a, 0), size * (i % 2 == 0 ? 1.04 : .94));
            for (int j = 0; j < 3; j++) rings[j][i] = hinge.plus(rim.minus(hinge), share[j]).plus(V.UP, size * up[j]);
        }
        m.sheet(rings, at.plus(V.UP, -size), Skin.plain(m.vary(m.pick(0xE4D8C0, 0xD8B8A0, 0xCFC8BC), .05, .03)));
    }

    /** A creeping mat of thick leaves like fingers, green to red, with runners at its edge and some flowers. */
    private static void icePlant(Maker m) {
        open(m);
        int[]  petals = {0xE07AB0, 0xEED868, 0xD85A9C};
        V[][]  mat = mound(m, Skin.plain(0x48602C), new V(0, 0, 0), .60, .09, .40, 20);
        for (int k = 0; k < 135; k++) {
            double s = Math.sqrt((k + .5) / 135), a = Maker.GOLDEN * k / Maker.TURN;
            V      rim = mat[0][k >= 115 ? k - 115 : (int) ((a - Math.floor(a)) * 20)], out = new V(rim.x(), 0, rim.z());
            V      at = out.times(s * 1.16).plus(V.towards(m.angle(), 0), m.range(0, .06)).plus(V.UP, .035 + .08 * (1 - s * s) + m.range(-.01, .03));
            piece(m, Skin.of(FINGERS).colour(m.pick(0x787878, 0x787878, 0x707C70, 0x8A6C68)), at, m.astray(V.UP.plus(out.unit(), .5 * s * s), .55), .27, .15);
        }
        for (int k = 0; k < 42; k++) {
            double r = .60 * Math.sqrt((k + .5) / 42), a = Maker.GOLDEN * k + 1;
            finger(m, new V(r * Math.cos(a), .05 + .07 * (1 - r * r / .4), r * Math.sin(a)), m.astray(V.UP, .8), m.range(.08, .12));
        }
        for (int k = 0; k < 8; k++) {
            V out = V.towards(Maker.GOLDEN * k + m.range(-.3, .3), 0), end = out.times(m.range(.76, .96)).plus(V.UP, .02);
            m.wood(m.limb(out.times(.55).plus(V.UP, .02), out, end.length() - .53, .010, .008, .3, 0), Skin.plain(0x9C5A3C), 4);
            piece(m, Skin.of(FINGERS), end.plus(V.UP, .03), V.UP.plus(out, .4), .24, .12);
            for (int j = 0; j < 3; j++) finger(m, end.plus(out, -.05 * j), V.towards(m.angle(), m.range(.3, 1.0)).plus(out, .5), m.range(.08, .11));
        }
        for (int k = 0; k < 6 + 5 * m.variant; k++) {
            double r = .62 * Math.sqrt(m.range(0, 1)), a = m.angle();
            V      at = new V(r * Math.cos(a), .12 + .08 * (1 - r * r / .4), r * Math.sin(a));
            m.dome(tinted(FLOWER, m.vary(petals[m.variant], .06, .03)), at, m.astray(V.UP, .5), m.anyWay(), m.range(.09, .12), -.06, 2);
        }
    }

    private static void finger(Maker m, V foot, V way, double length) {
        m.wood(m.limb(foot, way, length, .016, .004, .3, .3), Skin.plain(m.vary(m.pick(0x8AB45C, 0x98BC68, 0xC46C50), .12, .05)), 4);
    }

    private Mosses() { }
}