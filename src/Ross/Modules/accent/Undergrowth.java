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
/** Ferns, large leaves and flowers of the forest floor. */
final class Undergrowth {

    // ---- Pictures ----------------------------------------------------------

    // Most are painted as wide as the canvas and laid narrower, which wastes none of it.
    private static final Picture FERN     = new Picture("fern", 2, .90f, Undergrowth::fernFrond);
    private static final Picture EAR      = new Picture("ear-leaf", 1, .70f, Undergrowth::earLeaf);
    private static final Picture STRAP    = new Picture("strap-leaf", 1, .50f, Undergrowth::strapLeaf);
    private static final Picture PADDLE   = new Picture("paddle-leaf", 1, .60f, Undergrowth::paddleLeaf);
    private static final Picture CALATHEA = new Picture("calathea-leaf", 1, .30f, Undergrowth::calatheaLeaf);
    private static final Picture FAN      = new Picture("palm-fan", 1, .60f, Undergrowth::palmFan);
    private static final Picture FEATHER  = new Picture("palm-feather", 1, .80f, Undergrowth::palmFeather);
    private static final Picture BLOOM    = new Picture("wildflower-bloom", 1, .10f, Undergrowth::bloom);

    static final List<Picture> PICTURES = List.of(FERN, EAR, STRAP, PADDLE, CALATHEA, FAN, FEATHER, BLOOM);

    /** Where its stalk meets them, as a share of the height of the canvas. */
    private static final float EAR_STALK = .28f, FAN_STALK = .30f;

    /** One frond, twice feathered, shaped like the head of a lance. To be laid .4 to .5 as wide as long. */
    private static void fernFrond(Painting p) {
        int   rows = 23;
        float x = p.metres / 2, y = 0, step = .86f / rows;
        for (int k = 0; k < rows; k++) {
            float s = k / (rows - 1f), shape = (float) (Math.pow(s / .30, .39) * Math.pow((1 - s) / .70, .91));
            Foliage.twig(p, x, y, Bunch.UP, step * 1.15f, .013f * (1 - .75f * s), 0x6E7038, .06f);
            y += step;
            for (int side = -1; side <= 1 && k > 0; side += 2) {
                pinna(p, x, y, Bunch.UP - side * (1.50f - .25f * s), side, .43f * shape + .006f, step, .02f + .0012f * k);
            }
        }
    }

    /** One of the feathers of a fern's frond, whose leaflets touch each other and get smaller to its tip. */
    private static void pinna(Painting p, float x, float y, float heading, int side, float length, float room, float z) {
        Foliage.Form form = new Foliage.Form(.35f, .5f, 0, 3, .4f, .0003f, .05f);
        int   pairs = Math.max(3, Math.round(length / .027f));
        float step = length / (pairs + .6f), a = heading - side * .10f;
        int   green = p.vary(0x3C6C2E, .10f, .04f);
        for (int k = 0; k <= pairs; k++) {
            float s = k / (float) pairs, size = room * .74f * (float) Math.pow(1 - .92f * s, .55) + .004f;
            Foliage.twig(p, x, y, a, step * 1.2f, .0034f * (1 - .5f * s), 0x93A050, z + .004f);
            x += step * Bunch.cos(a);
            y += step * Bunch.sin(a);
            a += side * .22f / pairs;
            for (int at = -1; at <= 1; at += 2) {
                float out = k == pairs ? a : a + at * 1.25f;
                Foliage.leaf(p, x, y, out, size * p.range(.94f, 1.06f), step * 1.12f, 0, form, z + .0004f * (k % 2),
                        p.vary(Painting.mix(green, 0x62893A, .55f * s), .07f, .03f), 0x84A052);
            }
        }
    }

    /** Half the width of a leaf at a share of its length, 1 for the whole canvas. */
    private interface Outline { float half(float s); }

    private interface Dye {
        /**
         * @param rim   0 on the midrib, 1 at the edge
         * @param off   1 on a side rib, 0 half way between two
         * @param grain -1 to 1, about, for blotches
         */
        int at(float s, float rim, float off, float grain);
    }

    /**
     * One leaf over all of the canvas.
     *
     * @param pairs of side ribs
     * @param lean  share of its length that those run forward to the edge
     * @param wave  how much its edge waves, as a share
     * @param torn  share of the places between ribs where wind has torn it
     */
    private static void whole(Painting p, int pairs, float lean, float wave, float torn, Outline outline, Dye dye) {
        int edge = p.next(), blotch = p.next(), tears = p.next();
        p.everywhere((i, u, v) -> {
            float s = v / .985f, x = 2 * u - 1;
            int   side = x < 0 ? 0 : 1;
            if (s >= 1) return;
            float wide = outline.half(s) * (1 - .5f * wave + .5f * wave * Noise.gradient(s, .25f + .5f * side, 11, 2, edge));
            if (wide <= 0 || Math.abs(x) >= wide) return;
            float rim = Math.abs(x) / wide, along = pairs * (s - lean * rim * (.4f + .6f * rim)) + .5f * side;
            int   gap = Math.round(along);
            if (torn > 0 && Noise.unit(gap, side, tears) < torn) {
                float deep = .25f + .65f * Noise.unit(gap, side + 5, tears), in = (rim - 1 + deep) / deep;
                if (in > 0 && Math.abs(along - gap) < .05f + .30f * in) return;
            }
            float off   = Math.abs(along - gap) * 2, bulge = 1 - (1 - off) * (1 - off) * (1 - off);
            float grain = Noise.fbm(u, v, 9, 9, 4, .6f, blotch);
            float high  = .05f + p.metres * (.05f * rim * (1 - .65f * rim) + .05f / pairs * bulge * (1 - .5f * rim) + .004f * wave * grain * rim);
            p.put(i, high, dye.at(s, rim, 1 - off, grain));
        });
    }

    /** Of something green that is lighter between its ribs, with pale side ribs and a midrib of a colour of its own. */
    private static int green(int dark, int light, int rib, int middle, float thick, float s, float rim, float off, float grain) {
        int c = Painting.mix(dark, light, .55f * (1 - off) + .25f * rim);
        c = Foliage.shade(c, 1 + .28f * grain);
        c = Painting.mix(c, rib, .42f * Noise.smooth(.80f, 1, off) * (1 - .5f * rim));
        return Painting.mix(c, middle, .9f * Noise.smooth(thick * (1.2f - s), .6f * thick * (1.2f - s), rim));
    }

    /** Shaped like an arrow's head, with two lobes behind the place where the stalk meets it, and pale ribs. */
    private static void earLeaf(Painting p) {
        int edge = p.next(), blotch = p.next();
        p.everywhere((i, u, v) -> {
            float x = Math.abs(2 * u - 1), side = u < .5f ? .25f : .75f, up = (v - EAR_STALK) / (.985f - EAR_STALK), outer, inner = 0;
            if (up >= 1) return;
            float waves = 1 + .05f * Noise.gradient(v, side, 9, 2, edge);
            if (up > 0) {
                outer = .94f * waves * (float) Math.pow(1 - Math.pow(up, 1.15), .80);
            } else {
                float back = -(v - EAR_STALK) / (EAR_STALK - .01f);
                if (back >= 1) return;
                outer = .94f * waves * (float) Math.pow(1 - Math.pow(back, 2.6), .42);
                inner = .03f + .50f * (float) Math.pow(back, .8);
            }
            if (x >= outer || x < inner) return;

            // ribs leave the midrib, or fan out from the stalk for the lobes
            float lean = .42f, y = v - EAR_STALK, across = x / 2, from = y - lean * across, along;
            along = from > 0 ? 7.5f * from / (1 - EAR_STALK) : (float) (-1.45 * (Math.atan(lean) - Math.atan2(y, across)));
            float off   = 1 - 2 * Math.abs(along - Math.round(along)), rim = x / outer;
            float grain = Noise.fbm(u, v, 9, 9, 4, .6f, blotch);
            float ribs  = Noise.smooth(.86f, 1, off) * (1 - .45f * rim);
            int   c = Painting.mix(0x2C5C32, 0x55853F, .50f * (1 - off) + .30f * rim);
            c = Foliage.shade(c, 1 + .25f * grain);
            c = Painting.mix(c, 0xA3BE7C, .70f * ribs);
            if (up > 0) c = Painting.mix(c, 0xB4C88A, .9f * Noise.smooth(.050f * (1.15f - up), .025f * (1.15f - up), x));
            c = Painting.mix(c, 0x8FB057, .5f * Noise.smooth(.955f, 1, rim));
            p.put(i, .05f + p.metres * (.045f * rim * (1 - .7f * rim) + .010f * (1 - off * off * off) * (1 - .5f * rim)), c);
        });
    }

    /** A long bright leaf, not divided, with a wavy edge and a dark midrib. */
    private static void strapLeaf(Painting p) {
        whole(p, 26, .10f, .20f, 0, s -> (float) (Math.pow(s / .50, .72) * Math.pow((1 - s) / .50, .72)),
                (s, rim, off, grain) -> green(0x507F34, 0x7A9F46, 0x98B45E, 0x4A3A20, .075f, s, rim, off, grain));
    }

    /** A blade as of a banana, torn here and there between its ribs, with a pale midrib. */
    private static void paddleLeaf(Painting p) {
        whole(p, 30, .07f, .07f, .34f, s -> (float) Math.pow(Math.sin(Math.PI * Math.pow(s, .82)), .42),
                (s, rim, off, grain) -> Painting.mix(green(0x366630, 0x5C8A40, 0x84A656, 0xB4C480, .075f, s, rim, off, grain),
                        0x9A7A3C, .75f * Noise.smooth(.93f, 1, rim + .12f * grain)));
    }

    /** Oval, dark along its ribs, with pale stripes between them that stop short of the edge. */
    private static void calatheaLeaf(Painting p) {
        whole(p, 9, .16f, .05f, 0, s -> (float) (Math.pow(s / .45, .40) * Math.pow((1 - s) / .55, .49)), (s, rim, off, grain) -> {
            float stripe = Noise.smooth(.55f, .22f, off + .30f * grain) * Noise.smooth(.90f, .74f, rim + .15f * grain) * Noise.smooth(.05f, .16f, rim);
            int   c = Foliage.shade(Painting.mix(0x23562E, 0x3C7A38, .6f * rim), 1 + .25f * grain);
            c = Painting.mix(c, 0x9DBE8A, .68f * stripe);
            return Painting.mix(c, 0xA9C87C, .8f * Noise.smooth(.06f * (1.2f - s), .03f * (1.2f - s), rim));
        });
    }

    /** Pleated round the end of its stalk, and split into narrow points from half way on. */
    private static void palmFan(Painting p) {
        int   rays = 21, chance = p.next(), blotch = p.next();
        float most = 2.15f;
        p.everywhere((i, u, v) -> {
            float x = 2 * (u - .5f), y = 2 * (v - FAN_STALK) / 1.38f, far = (float) Math.hypot(x, y), turn = (float) Math.atan2(x, y);
            if (Math.abs(turn) >= most) return;
            float along = (turn / most + 1) / 2 * rays, in = along - Noise.floor(along), off = 2 * in - 1;
            int   ray   = Noise.floor(along);
            float reach = (.99f - .05f * turn * turn) * (.90f + .10f * Noise.unit(ray, 3, chance)), split = .40f + .12f * Noise.unit(ray, 4, chance);
            float s     = far / reach;
            if (s >= 1) return;
            float free = (s - split) / (1 - split), half = free <= 0 ? 1 : .96f * (1 - (float) Math.pow(free, 1.7));
            if (Math.abs(off) >= half) return;
            float grain = Noise.fbm(u, v, 9, 9, 4, .6f, blotch);
            int   c = Painting.mix(0x34622E, 0x668C42, .55f * s + .35f * (1 - Math.abs(off)));
            c = Foliage.shade(c, (off > 0 ? 1.10f : .88f) * (1 + .22f * grain) * (.92f + .16f * Noise.unit(ray, 5, chance)));
            c = Painting.mix(c, 0x9CB068, .55f * Noise.smooth(.14f, .04f, Math.abs(off)));
            if (Noise.unit(ray, 6, chance) < .5f) c = Painting.mix(c, 0xA08A4C, .8f * Noise.smooth(.86f, .97f, s));
            p.put(i, .05f + .012f * (1 - Math.abs(off)) - .02f * s * s, c);
        });
    }

    /** Long narrow leaflets at both sides of a rib. To be laid half as wide as long. */
    private static void palmFeather(Painting p) {
        int   rows = 22;
        float x = p.metres / 2, y = 0, step = .66f / rows;
        for (int k = 0; k <= rows; k++) {
            float s = k / (float) rows, length = .36f * (float) (Math.pow(Math.sin(Math.PI * (.16 + .70 * s)), .7));
            Foliage.twig(p, x, y, Bunch.UP, step * 1.15f, .015f * (1 - .7f * s), 0x9AA650, .09f);
            y += step;
            for (int side = -1; side <= 1; side += 2) {
                int green = p.vary(Painting.mix(0x34662E, 0x628C40, s), .12f, .04f);
                Strokes.blade(p, x, y, Bunch.UP - side * (1.20f - .85f * s * s + p.range(-.06f, .06f)), length * p.range(.94f, 1.04f), .030f, side * .28f,
                        .06f + .001f * k, .04f, .01f, -.004f, 1, green, Painting.mix(green, 0x86A450, .5f));
            }
        }
    }

    /** One flower seen from above, nearly white, to be given its colour by its skin. */
    private static void bloom(Painting p) {
        Foliage.Form petal = new Foliage.Form(.55f, .22f, 0, 5, .7f, .0002f, .06f);
        float m = p.metres / 2;
        for (int k = 0; k < 11; k++) {
            float a = k * 2 * (float) Math.PI / 11 + p.range(-.08f, .08f);
            Foliage.leaf(p, m + .004f * Bunch.cos(a), m + .004f * Bunch.sin(a), a, .0435f * p.range(.92f, 1), .0255f, 0, petal, .02f + .0015f * (k % 3),
                    p.vary(0xCFCBC4, .04f, .02f), 0xB4AEA6);
        }
        for (int k = 0; k < 90; k++) {
            float s = k / 90f, r = .0125f * (float) Math.sqrt(s), a = 2.39996f * k, top = .036f - .006f * s;
            int   seed = p.vary(Painting.mix(0xA88428, 0xD9AE3A, s), .12f, .04f);
            p.around(m + r * Bunch.cos(a), m + r * Bunch.sin(a), .0016f, (i, dx, dy) -> p.put(i, top - 200 * (dx * dx + dy * dy), seed));
        }
    }

    // ---- The plants --------------------------------------------------------

    static final List<Accent> ALL = List.of(
            Accent.of("Shield fern",      Sort.UNDERGROWTH, Damp.WET, Warmth.ANY,  1.8, .8,  Undergrowth::shieldFern, LIGHT_CANOPY, DENSE_JUNGLE, SWAMP_FOREST, CLOUD_FOREST),
            Accent.of("Elephant ear",     Sort.UNDERGROWTH, Damp.WET, Warmth.HOT,  1.9, 1.5, Undergrowth::elephantEar, SWAMP_FOREST, DENSE_JUNGLE, CLEARING),
            Accent.of("Wild ginger",      Sort.UNDERGROWTH, Damp.WET, Warmth.HOT,  1.5, 1.6, Undergrowth::wildGinger, DENSE_JUNGLE, LIGHT_CANOPY),
            Accent.of("Bird's nest fern", Sort.UNDERGROWTH, Damp.WET, Warmth.MILD, 1.6, .8,  Undergrowth::nestFern, DENSE_JUNGLE, SWAMP_FOREST, CLOUD_FOREST),
            Accent.of("Dwarf palm",       Sort.UNDERGROWTH, Damp.ANY, Warmth.HOT,  1.8, 1.4, Undergrowth::dwarfPalm, LIGHT_CANOPY, DENSE_JUNGLE, CLEARING),
            Accent.of("Heliconia",        Sort.UNDERGROWTH, Damp.WET, Warmth.HOT,  1.6, 2.0, Undergrowth::heliconia, CLEARING, LIGHT_CANOPY, DENSE_JUNGLE),
            Accent.of("Bracken",          Sort.UNDERGROWTH, Damp.DRY, Warmth.ANY,  1.9, 1.1, Undergrowth::bracken, LIGHT_CANOPY, CLEARING, GRASSLAND, DENSE_JUNGLE),
            Accent.of("Young tree fern",  Sort.UNDERGROWTH, Damp.WET, Warmth.COOL, 2.4, 1.9, Undergrowth::treeFern, CLOUD_FOREST),
            Accent.of("Calathea",         Sort.UNDERGROWTH, Damp.ANY, Warmth.HOT,  1.0, .7,  Undergrowth::calathea, DENSE_JUNGLE, LIGHT_CANOPY),
            Accent.of("Saplings",         Sort.UNDERGROWTH, Damp.DRY, Warmth.ANY,  1.3, 1.3, Undergrowth::saplings, DENSE_JUNGLE, LIGHT_CANOPY, CLOUD_FOREST, SWAMP_FOREST),
            Accent.of("Mushrooms",        Sort.UNDERGROWTH, Damp.WET, Warmth.MILD, .6,  .25, Undergrowth::mushrooms, LIGHT_CANOPY, DENSE_JUNGLE, CLOUD_FOREST, SWAMP_FOREST),
            Accent.of("Wildflowers",      Sort.UNDERGROWTH, Damp.ANY, Warmth.MILD, 1.1, .7,  Undergrowth::wildflowers, GRASSLAND, CLEARING, COAST_GRASS));

    /** A shuttlecock of fronds that rise and arch over, fresh green in its middle, some old ones brown on the ground. */
    private static void shieldFern(Maker m) {
        m.light(.62, .30);
        m.round(new V(0, -.4, 0), 0, 1);
        V foot = new V(0, .02, 0);
        for (int k = 0; k < 4 + m.variant; k++) {
            double long1 = m.range(.6, .8);
            m.frond(Skin.of(FERN).colour(m.vary(0xA06850, .12, .03)).withered(.55), foot, V.towards(m.angle(), .22), V.UP, long1, long1 * .42, .35, .08, 3);
        }
        // one still small and steep, one tall, one old and wide with young ones coming
        double[] low = {1.05, 1.02, .88}, size = {1.02, 1.30, 1.20};
        shuttlecock(m, foot, size[m.variant], .40, 17 + 5 * m.variant, low[m.variant], 1.50, .95, 1.65);
        for (int k = 0; k < 4 && m.variant == 2; k++) crozier(m, foot, 1.6 * k, m.range(.30, .42), .010);
    }

    /**
     * Fronds of a fern round one point, the inner ones younger, steeper, shorter and a fresher green.
     *
     * @param size  metres along the outer ones, about
     * @param slim  how wide they are, as a share of their length
     * @param low   radians up from level at their feet of the outermost, {@code steep} of the innermost
     * @param young radians that the innermost bend over to their tips, {@code old} the outermost
     */
    private static void shuttlecock(Maker m, V at, double size, double slim, int count, double low, double steep, double young, double old) {
        double begin = m.angle();
        for (int k = 0; k < count; k++) {
            double in = 1 - (k + .5) / count, long1 = size * (1 - .28 * in) * m.range(.88, 1.08);
            int    colour = m.vary(Painting.mix(0x64706C, 0x908C70, (float) in), .08, .03);
            m.frond(Skin.of(FERN).colour(colour), at, V.towards(begin + Maker.GOLDEN * k + m.range(-.2, .2), low + (steep - low) * in + m.range(-.07, .07)),
                    V.UP, long1, long1 * slim * m.range(.92, 1.08), (old + (young - old) * in) * m.range(.88, 1.12), .10, 7);
        }
    }

    /** A point just below the ground, where a stalk begins. */
    private static V root(double azimuth, double out) { return V.towards(azimuth, 0).times(out).plus(V.UP, -.02); }

    /** A stalk that bends evenly by {@code up} radians, upward or if negative down, in few pieces. */
    private static Limb stalk(V from, V way, double length, double thick, double thin, double up, int pieces) {
        V[]      at = new V[pieces + 1];
        double[] radius = new double[pieces + 1];
        V        now = from;
        way = way.unit();
        for (int i = 0; i <= pieces; i++) {
            at[i]     = now;
            radius[i] = thick + (thin - thick) * i / pieces;
            now = now.plus(way, length / pieces);
            way = way.plus(V.UP.square(way), Math.tan(up / pieces)).unit();
        }
        return new Limb(at, radius);
    }

    /** A leaf whose stalk ends at {@code at} and meets it at {@code held} of its length. */
    private static void held(Maker m, Skin skin, V at, V way, V facing, double long1, double wide, double droop, double cup, double held, int steps) {
        m.frond(skin, at.plus(way.unit(), -held * long1), way, facing, long1, wide, droop, cup, steps);
    }

    /** A dead leaf or more lying about. */
    private static void deadLeaves(Maker m, int count, double reach, double size) {
        for (int k = 0; k < count; k++) {
            V at = V.towards(m.angle(), 0).times(reach * Math.sqrt(m.range(.02, 1))).plus(V.UP, m.range(.008, .02));
            double long1 = size * m.range(.7, 1.2);
            m.frond(Skin.of(STRAP).colour(m.pick(0x8C6A50, 0xA07848, 0x6E5444, 0x94805C)).withered(m.range(.75, 1)), at, V.towards(m.angle(), m.range(0, .15)), V.UP,
                    long1, long1 * m.range(.40, .55), m.range(-.3, .6), -.12, 2);
        }
    }

    /** Huge leaves like arrow heads that hang from tall thick stalks, a rolled young one among them. */
    private static void elephantEar(Maker m) {
        m.light(.70, .45);
        m.round(new V(0, -.2, 0), 0, 1);
        int    count = 10 + 4 * m.variant;
        double begin = m.angle();
        for (int k = 0; k < count; k++) {
            double out = (k + .5) / count, a = begin + Maker.GOLDEN * k + m.range(-.25, .25);
            V      side = V.towards(a, 0);
            Limb   stalk = stalk(root(a, .03 + .05 * out), V.towards(a, 1.42 - .55 * out), (1.36 - .50 * out - .13 * m.variant) * m.range(.9, 1.1), .024, .010, -.25 - .45 * out, 5);
            int    green = m.vary(Painting.mix(0x8C8A70, 0x707E7C, (float) out), .10, .03);
            m.wood(stalk, Skin.plain(m.vary(0x6E8C48, .10, .04)), 4);
            double size = m.range(.64, .82) * (1.10 - .10 * m.variant);
            held(m, Skin.of(EAR).colour(green), stalk.point(1), side.plus(V.UP, -m.range(.55, 1.5)).plus(m.anyWay(), .15), side.plus(V.UP, 1),
                    size, size * .84, m.range(.25, .6), -.05, EAR_STALK, 5);
        }
        Limb young = stalk(root(begin, 0), V.towards(begin, 1.45), 1.25, .018, .010, .05, 4);
        m.wood(young, Skin.plain(0x7E9A50), 4);
        m.wood(stalk(young.point(1), young.direction(1), .32, .024, .002, -.2, 3), Skin.plain(0x9CB860), 6);
    }

    /** Leaning canes with long pointed leaves in two ranks, and red cones on stalks of their own at the foot of some. */
    private static void wildGinger(Maker m) {
        m.light(.60, .45);
        m.round(new V(0, -.1, 0), 0, 1);
        int    canes = 8 + 2 * m.variant;
        double begin = m.angle();
        for (int k = 0; k < canes; k++) {
            double out = (k + .5) / canes, a = begin + Maker.GOLDEN * k;
            Limb   cane = stalk(root(a, .04 + .14 * out), V.towards(a, 1.54 - .16 * out), (1.62 - .40 * out) * m.range(.85, 1.05), .015, .006, -.25 - .22 * out, 6);
            m.wood(cane, Skin.plain(m.vary(0x7A8E44, .10, .05)), 4);
            int leaves = 11, green = m.vary(0x5C7466, .12, .04);
            for (int i = 0; i < leaves; i++) {
                double t = .26 + .74 * i / (leaves - 1), long1 = m.range(.33, .42) * (1.05 - .6 * Math.pow(t - .55, 2));
                V      dir = cane.direction(t), side = dir.cross(V.UP).unit().times(i % 2 == 0 ? 1 : -1);
                V      way = i == leaves - 1 ? dir : side.plus(dir, .75 + .6 * t).plus(m.anyWay(), .14);
                m.frond(Skin.of(STRAP).colour(m.vary(green, .08, .02)), cane.point(t), way, V.UP, long1, long1 * .27, m.range(.6, 1.3), -.10, 3);
            }
        }
        for (int k = 0; k < 2 + m.variant; k++) {
            Limb stem = stalk(root(m.angle(), m.range(.22, .42)), V.towards(m.angle(), 1.35), m.range(.10, .24), .012, .012, .1, 2);
            m.wood(stem, Skin.plain(0x8C7A48), 4);
            m.turned(Skin.plain(m.vary(0xB4281E, .10, .03)).rough(.5), stem.point(.95), stem.direction(1), new double[] {.012, .042, .030, .050, .036, .048, .032, .036, .022, .022, 0},
                    new double[] {0, .02, .035, .06, .07, .10, .11, .14, .15, .17, .20}, 8);
        }
    }

    /** A bowl of broad wavy leaves in one piece, bright, with a dark midrib, round a brown heart. */
    private static void nestFern(Maker m) {
        m.light(.65, .30);
        m.round(new V(0, -.3, 0), 0, 1);
        m.lump(Skin.plain(0x54402C).rough(.8), new V(0, -.03, 0), new V(.11, .10, .11), .5, 5, 0, 12);
        int    count = 26 + 5 * m.variant;
        double begin = m.angle(), steep = .74 - .20 * m.variant, size = .84 + .04 * m.variant;
        for (int k = 0; k < count; k++) {
            double in = 1 - (k + .5) / count, a = begin + Maker.GOLDEN * k + m.range(-.15, .15), long1 = size * (1 - .55 * in * in) * m.range(.88, 1.1);
            int    colour = m.vary(Painting.mix(0x6A766C, 0x8A8670, (float) in), .08, .03);
            m.frond(Skin.of(STRAP).colour(colour), V.towards(a, 0).times(.06 - .05 * in).plus(V.UP, .02 + .08 * in), V.towards(a, steep + (1.45 - steep) * in), V.UP,
                    long1, long1 * m.range(.26, .32), (.95 - .6 * in) * m.range(.8, 1.3), -.12, 6);
        }
        for (int k = 0; k < 5; k++) {
            m.frond(Skin.of(STRAP).colour(0x96785A).withered(.9), new V(0, .05, 0), V.towards(m.angle(), .2), V.UP, .65, .15, .6, .1, 4);
        }
    }

    /** Thin stems from one foot, each with a head of leaves: pleated fans, or for one variant feathers. */
    private static void dwarfPalm(Maker m) {
        m.light(.60, .50);
        m.round(new V(0, 0, 0), 0, 1);
        boolean feathers = m.variant == 1;
        int     stems = feathers ? 6 : 4 + m.variant;
        double  begin = m.angle();
        for (int k = 0; k < stems; k++) {
            double out = (k + .5) / stems, a = begin + Maker.GOLDEN * k;
            Limb   stem = m.limb(V.towards(a, 0).times(.06 + .12 * out).plus(V.UP, -.02), V.towards(a, 1.5 - .45 * out), (.95 - .60 * out) * m.range(.9, 1.1), .030, .024, .15, .15);
            m.wood(stem, Skin.of(Bark.PALM).colour(0x7C7462), 6);
            int leaves = feathers ? 8 : 7;
            for (int i = 0; i < leaves; i++) {
                double low = (i + .5) / leaves, turn = m.angle() * .1 + Maker.GOLDEN * i, up = 1.35 - 1.35 * low;
                int    green = m.vary(Painting.mix(0x908C70, 0x6E7A70, (float) low), .09, .03);
                V      top = stem.point(1).plus(V.UP, -.05 * low);
                if (feathers) {
                    double long1 = m.range(.62, .78);
                    m.frond(Skin.of(FEATHER).colour(green), top, V.towards(turn, up), V.UP, long1, long1 * .55, m.range(.9, 1.4), .14, 6);
                } else {
                    Limb   hold = stalk(top, V.towards(turn, up), m.range(.26, .36), .009, .006, -.35, 2);
                    double size = m.range(.42, .54);
                    V      way = hold.direction(1).plus(V.UP, -.35);
                    m.wood(hold, Skin.plain(0x7C9048), 4);
                    held(m, Skin.of(FAN).colour(green), hold.point(1), way, V.UP.plus(V.towards(turn, 0), .5), size, size, m.range(.3, .7), .10, FAN_STALK, 4);
                }
            }
        }
    }

    /** Upright shoots with torn paddles as of a banana, and zigzag flowers of red boats with yellow edges, hanging for one variant. */
    private static void heliconia(Maker m) {
        m.light(.60, .60);
        m.round(new V(0, .2, 0), 0, 1);
        int     shoots = 7 + m.variant;
        boolean hanging = m.variant == 1;
        double  begin = m.angle();
        for (int k = 0; k < shoots; k++) {
            double out = (k + .5) / shoots, a = begin + Maker.GOLDEN * k, plane = m.angle();
            Limb   stem = stalk(root(a, .28 * Math.sqrt(out)), V.towards(a, 1.54 - .16 * out), m.range(.85, 1.10) * (1.1 - .3 * out), .026, .013, .05, 4);
            m.wood(stem, Skin.plain(m.vary(0x8C9C5C, .10, .04)), 6);
            for (int i = 0; i < 4; i++) {
                double t = .28 + .24 * i, long1 = m.range(.70, .86) * (i == 3 ? 1.1 : 1);
                V      side = V.towards(plane + Math.PI * i + m.range(-.3, .3), 0), way = side.plus(V.UP, 1.7 + .8 * i);
                Limb   hold = stalk(stem.point(t), way, .14, .011, .007, -.1, 1);
                m.wood(hold, Skin.plain(0x86A052), 4);
                m.frond(Skin.of(PADDLE).colour(m.vary(Painting.mix(0x68746C, 0x8C8C74, i / 3f), .09, .03)), hold.point(1), hold.direction(1), side.times(-.3).plus(V.UP, 1), long1, long1 * m.range(.29, .35),
                        m.range(.45, .95), -.10, 6);
            }
            if (k % 2 == 0) zigzag(m, stem.point(.85), V.towards(plane + 1.5, hanging ? .75 : 1.25), hanging);
        }
    }

    /** The flower of a heliconia: boat-shaped bracts by turns at both sides of a bent stem. */
    private static void zigzag(Maker m, V from, V way, boolean hanging) {
        Limb hold = stalk(from, way, hanging ? .42 : .38, .009, .007, hanging ? -1.9 : .15, hanging ? 5 : 2);
        m.wood(hold, Skin.plain(0xA8402C), 4);
        V    dir = hanging ? hold.direction(1).plus(V.UP, -1.2).unit() : hold.direction(1), side = dir.cross(V.towards(m.angle(), 0)).unit(), at = hold.point(1);
        int  boats = 7;
        for (int i = 0; i < boats; i++) {
            double s = i / (boats - 1.0), sign = i % 2 == 0 ? 1 : -1, long1 = .19 - .09 * s;
            V      out = side.times(sign).plus(dir, .55 + .5 * s), next = at.plus(dir, .052 - .02 * s).plus(side, sign * .010);
            m.wood(new Limb(new V[] {at, next}, new double[] {.009, .008}), Skin.plain(0xC03A24), 4);
            V      mid = at.plus(out.unit(), long1 * .45), tip = at.plus(out.unit(), long1).plus(dir, .02);
            m.wood(new Limb(new V[] {at, mid, tip}, new double[] {.014, .021 - .008 * s, .001}), Skin.plain(m.vary(0xC4301F, .08, .02)), 4);
            m.wood(new Limb(new V[] {mid.plus(dir, .013), tip.plus(dir, .008)}, new double[] {.013 - .004 * s, .002}), Skin.plain(0xE0B030), 4);
            at = next;
        }
    }

    /** Stalks apart from each other, each with one level frond in the shape of a triangle, some rust brown. */
    private static void bracken(Maker m) {
        m.light(.65, .40);
        m.round(new V(0, -.3, 0), 0, 1);
        int    count = 14 + 2 * m.variant;
        double begin = m.angle(), old = .16 + .16 * m.variant;
        for (int k = 0; k < count; k++) {
            double out = Math.sqrt((k + .5) / count), a = begin + Maker.GOLDEN * k, turn = m.angle();
            boolean rust = m.chance(old);
            double high = (rust ? m.range(.35, .65) : .90) * (1.1 - .45 * out) * m.range(.80, 1.1), size = m.range(.48, .64);
            Skin   leaf = rust ? Skin.of(FERN).colour(m.vary(0xB04C48, .14, .04)) : Skin.of(FERN).colour(m.vary(0x827C64, .10, .04));
            Skin   wood = Skin.plain(rust ? 0x7A4A28 : 0x8A8A44);
            Limb   stalk = stalk(root(a, .55 * out), V.towards(turn, 1.42), high, .010, .007, -.15, 3);
            Limb   rib = stalk(stalk.point(1), V.towards(turn, .75), size, .006, .002, -.95, 4);
            m.wood(stalk, wood, 4);
            m.wood(rib, wood, 4);
            for (int i = 0; i < 5; i++) {
                double t = .10 + .16 * i, long1 = size * (.72 - .13 * i) * m.range(.92, 1.08);
                V      dir = rib.direction(t), side = dir.cross(V.UP).unit();
                for (int s = -1; s <= 1; s += 2) {
                    m.frond(leaf, rib.point(t), side.times(s).plus(dir, .42).plus(m.anyWay(), .12), V.UP, long1, long1 * .46, m.range(.3, .9), .10, 3);
                }
            }
            m.frond(leaf, rib.point(.72), rib.direction(.72), V.UP, size * .38, size * .20, .3, .06, 2);
        }
    }

    /** A short dark trunk full of fibres and moss, a wide wheel of large fronds, and rolled young ones in the middle. */
    private static void treeFern(Maker m) {
        m.light(.60, .70);
        double high = .72 + .17 * m.variant;
        Limb   trunk = m.limb(new V(0, -.05, 0), V.towards(m.angle(), 1.40), high, .17, .10, .15, .15);
        V      top = trunk.point(1);
        m.log(trunk, Skin.of(Bark.STRINGY).colour(0x5C4838).mossy(1), Skin.plain(0x3A2A1C), 12, .35, 0);
        m.lump(Skin.plain(0x3A2A1C).rough(.9), top, new V(.12, .10, .12), .3, 5, 0, 10);
        m.round(top.plus(V.UP, -.9), 0, 1);
        for (int k = 0; k < 3 + 2 * m.variant; k++) {
            m.frond(Skin.of(FERN).colour(m.vary(0x986050, .12, .03)).withered(.55), top.plus(V.UP, -.03), V.towards(m.angle(), .1), V.UP, m.range(.55, .75), .26, 2.0, .08, 5);
        }
        shuttlecock(m, top, 1.45, .38, 19 + 3 * m.variant, .48, 1.30, .85, 1.25);
        for (int k = 0; k < 3 + m.variant; k++) crozier(m, top.plus(V.UP, .04), k * 2.2 + m.range(0, 1), m.range(.34, .56), .017);
    }

    /** A young frond of a fern, still rolled up at its end, its stalk of radius {@code thick}. */
    private static void crozier(Maker m, V from, double azimuth, double high, double thick) {
        int      straight = 3, points = 14;
        V[]      at = new V[points];
        double[] radius = new double[points];
        V        out = V.towards(azimuth, 0), now = from;
        double   up = 1.75, step = high / straight;
        for (int i = 0; i < points; i++) {
            at[i]     = now;
            radius[i] = thick * (1 - .045 * i);
            if (i >= straight) {
                up  -= .72;
                step = 3.4 * thick * Math.pow(.90, i - straight);
            }
            now = now.plus(out.times(Math.cos(up)).plus(V.UP, Math.sin(up)), step);
        }
        m.wood(new Limb(at, radius), Skin.plain(m.vary(0x7C7A3A, .12, .05)).rough(.8), 4);
    }

    /** A clump of oval leaves on thin stalks, dark with pale stripes, wine red below but for the first variant. */
    private static void calathea(Maker m) {
        m.light(.60, .30);
        m.round(new V(0, -.2, 0), 0, 1);
        int    count = 20 + 4 * m.variant;
        double begin = m.angle();
        for (int k = 0; k < count; k++) {
            double out = (k + .5) / count, a = begin + Maker.GOLDEN * k + m.range(-.2, .2), long1 = m.range(.27, .35), wide = long1 * .62, droop = m.range(.4, .8);
            Limb   hold = stalk(root(a, .02 + .10 * out), V.towards(a, 1.45 - .70 * out), (.46 - .26 * out) * m.range(.9, 1.15), .006, .004, -.25, 2);
            V      way = V.towards(a, 1.25 - 1.40 * out + m.range(-.15, .15)), at = hold.point(1), facing = V.UP;
            int    colour = m.vary(0x808478, .10, .03);
            m.wood(hold, Skin.plain(m.variant == 0 ? 0x6E8A48 : 0x7A3E3A), 4);
            m.frond(Skin.of(CALATHEA).colour(colour), at, way, facing, long1, wide, droop, -.07, 4);
            if (m.variant > 0) m.frond(Skin.of(CALATHEA).colour(0xC8344C), at.plus(facing.square(way.unit()), -.008), way, facing, long1, wide * .98, droop, -.07, 4);
        }
    }

    /** A few thin young trees with sparse leaves, some of those withered, and dead ones on the ground. */
    private static void saplings(Maker m) {
        m.light(.70, .30);
        m.round(new V(0, -.2, 0), 0, 1);
        int count = 4 + m.variant;
        for (int k = 0; k < count; k++) {
            V      at = V.towards(Maker.GOLDEN * k + m.range(0, .8), 0).times(.40 * Math.sqrt((k + .3) / count));
            double high = m.range(.65, 1.25) * (k == 0 ? 1.15 : 1);
            Limb   stem = m.limb(at.plus(V.UP, -.01), V.towards(m.angle(), 1.40), high, .013, .004, .35, .2);
            Skin   wood = Skin.of(Bark.PATCHWORK).colour(m.pick(0x7A6A58, 0x685C4C, 0x8A7A64));
            int    green = m.vary(m.pick(0x5C7060, 0x74806A, 0x808060), .08, .03);
            m.wood(stem, wood, 4);
            for (int i = 0; i < 6; i++) {
                double t = .34 + .12 * i;
                V      way = V.towards(Maker.GOLDEN * i + k, m.range(.3, .8));
                Limb   twig = stalk(stem.point(t), way, high * m.range(.18, .30) * (1.2 - .6 * t), .005, .002, .1, 2);
                m.wood(twig, wood, 4);
                for (int j = 0; j < 4; j++) sprout(m, twig, .4 + .2 * j, j, green);
            }
            for (int j = 0; j < 4; j++) sprout(m, stem, .82 + .06 * j, j, green);
        }
        deadLeaves(m, 26, .62, .15);
    }

    /** One leaf of a young tree. */
    private static void sprout(Maker m, Limb twig, double t, int number, int green) {
        V      dir = twig.direction(t), side = dir.cross(V.UP).unit().times(number % 2 == 0 ? 1 : -1);
        double long1 = m.range(.13, .20);
        Skin   skin = m.chance(.14) ? Skin.of(STRAP).colour(0xA08050).withered(.8) : Skin.of(STRAP).colour(m.vary(green, .10, .04));
        m.frond(skin, twig.point(t), side.plus(dir, .8).plus(m.anyWay(), .35), V.UP, long1, long1 * .42, m.range(.3, 1.0), -.08, 2);
    }

    /** A troop of caps from buttons to old ones that turn up: honey brown domes, lilac funnels or scarlet cones. */
    private static void mushrooms(Maker m) {
        m.light(.80, .06);
        m.round(new V(0, -.3, 0), 0, 1);
        int[] caps  = {0x9C6430, 0x86708C, 0xA02C1E}, under = {0xE0C898, 0xD8C8D4, 0xE8C070}, stems = {0xD8C4A0, 0xD0C4CC, 0xE0B050};
        int   count = 12 + m.variant;
        for (int k = 0; k < count; k++) {
            double s = k / (count - 1.0), age = Math.min(1, Math.max(0, 1.1 - s + m.range(-.2, .2))), a = Maker.GOLDEN * k + m.range(-.3, .3);
            double wide = (.024 + .046 * age) * m.range(.80, 1.25), high = (.07 + .13 * age) * m.range(.8, 1.2);
            V      at = V.towards(a, 0).times(.26 * Math.sqrt(s) * m.range(.9, 1.1)).plus(V.UP, -.008);
            Limb   stem = stalk(at, V.towards(a, 1.30), high, wide * .17 + .003, wide * .13 + .002, .2, 3);
            m.wood(stem, Skin.plain(m.vary(stems[m.variant], .06, .02)), 6);
            cap(m, stem.point(1), stem.direction(1).plus(m.anyWay(), .18), wide, age, Skin.plain(m.vary(caps[m.variant], .14, .04)).rough(.7), Skin.plain(under[m.variant]));
        }
        deadLeaves(m, 9, .30, .12);
    }

    /**
     * A cap, pale below.
     *
     * @param wide its radius, metres
     * @param age  0 for a button, 1 for one that is open all the way
     */
    private static void cap(Maker m, V at, V axis, double wide, double age, Skin top, Skin under) {
        double[] flat  = m.variant == 0 ? new double[] {-.12, .10, .24, .33, .37} : m.variant == 1 ? new double[] {.36, .34, .20, .06, 0} : new double[] {-.05, .16, .42, .72, .95};
        double[] round = {-.45, .10, .55, .82, .95}, radii = new double[6], heights = new double[6];
        double[] share = {1, .93, .66, .34, .0};
        radii[0]   = wide * .94;
        heights[0] = wide * (round[0] + (flat[0] - round[0]) * age - .07);
        for (int j = 0; j < 5; j++) {
            radii[j + 1]   = wide * share[j];
            heights[j + 1] = wide * (round[j] + (flat[j] - round[j]) * age);
        }
        m.turned(top, at, axis, radii, heights, 14);
        m.turned(under, at, axis, new double[] {wide * .12, wide * .94}, new double[] {-wide * .10, heights[0]}, 14);
    }

    /** A loose clump of stems with narrow leaves and flowers above them, of other colours for each variant. */
    private static void wildflowers(Maker m) {
        m.light(.70, .22);
        m.round(new V(0, -.4, 0), 0, 1);
        int[][] mixes = {{0x767472, 0x767472, 0x80681C}, {0x4A3C78, 0x5E4478, 0x7C525E}, {0x7C2E16, 0x804618, 0x80691C}};
        int     count = 34 + 4 * m.variant;
        for (int k = 0; k < count; k++) {
            double out = Math.sqrt((k + .5) / count), a = Maker.GOLDEN * k + m.range(-.3, .3), high = m.range(.40, .74) * (1.08 - .35 * out);
            Limb   stem = stalk(root(a, .42 * out), V.towards(a + m.range(-.8, .8), m.range(1.15, 1.5)), high, .005, .003, .12, 3);
            int    kind = m.count(0, 2), green = m.vary(0x687468, .12, .04), colour = m.vary(mixes[m.variant][kind], .08, .03);
            m.wood(stem, Skin.plain(0x6A8A40), 4);
            for (int i = 0; i < 4; i++) {
                double long1 = m.range(.16, .26) * (1.1 - .22 * i);
                m.frond(Skin.of(STRAP).colour(green), stem.point(.02 + .2 * i), V.towards(m.angle(), m.range(.5, 1.1)), V.UP, long1, long1 * .20, m.range(.5, 1.1), -.08, 2);
            }
            V top = stem.point(1), way = stem.direction(1);
            if (m.variant == 1 && kind < 2) {
                for (int i = 0; i < 9; i++) {
                    V side = V.towards(Maker.GOLDEN * i, .25);
                    m.dome(Skin.of(BLOOM).colour(colour), top.plus(way, .028 * (i - 6)).plus(side, .014), side, way, .062 - .003 * i, 0, 1);
                }
            } else {
                m.dome(Skin.of(BLOOM).colour(colour), top, way.plus(m.anyWay(), .45), m.anyWay(), kind == 2 ? .075 : m.range(.095, .125), kind == 2 ? -.12 : .06, 2);
            }
        }
    }

    private Undergrowth() { }
}